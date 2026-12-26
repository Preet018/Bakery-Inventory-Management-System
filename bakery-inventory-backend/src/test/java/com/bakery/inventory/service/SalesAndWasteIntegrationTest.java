package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.dashboard.SalesReportResponse;
import com.bakery.inventory.dto.dashboard.WasteReportResponse;
import com.bakery.inventory.dto.inventory.StockDamageRequest;
import com.bakery.inventory.dto.inventory.StockPurchaseRequest;
import com.bakery.inventory.entity.Product;
import com.bakery.inventory.entity.RoleName;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The reports cover every order in a period, and the test database keeps rows from earlier runs. So each test
 * moves the clock to its own random stretch of the far future, where nothing else has happened.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SalesAndWasteIntegrationTest {

    private static final ZoneId BAKERY = ZoneId.of("Asia/Kolkata");

    @MockitoBean
    private PaymentGateway paymentGateway;

    @MockitoSpyBean
    private Clock clock;

    @Autowired private MockMvc mockMvc;
    @Autowired private TestFixtures fixtures;
    @Autowired private DashboardService dashboardService;
    @Autowired private InventoryService inventoryService;
    @Autowired private CustomerOrderService customerOrderService;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private LocalDate today;
    private TestFixtures.Customer customer;

    @BeforeEach
    void setUp() {
        TestFixtures.acceptAllPayments(paymentGateway);
        doReturn(BAKERY).when(clock).getZone();
        today = LocalDate.of(2200, 1, 1).plusDays(ThreadLocalRandom.current().nextLong(1_000_000));
        goTo(today, LocalTime.NOON);
        customer = fixtures.customer();
    }

    private void goTo(LocalDate day, LocalTime time) {
        Instant instant = day.atTime(time).atZone(BAKERY).toInstant();
        doReturn(instant).when(clock).instant();
    }

    private CustomerOrderResponse sell(Product product, int quantity) {
        CustomerOrderResponse order = fixtures.order(customer, product, quantity);
        fixtures.pay(customer, order);
        return order;
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "expected " + expected + " but was " + actual);
    }

    @Test
    void salesAreCountedOnTheBakerysOwnDayAndOnlyInsideThePeriod() {
        Product product = fixtures.productWithStock(20);

        goTo(today.minusDays(7), LocalTime.of(23, 59));
        sell(product, 1); // the day before the 7 days start
        goTo(today.minusDays(6), LocalTime.of(0, 10));
        sell(product, 2); // still the previous day in UTC
        goTo(today, LocalTime.of(23, 50));
        sell(product, 3);
        sell(product, 4);

        SalesReportResponse sales = dashboardService.getSales(7);

        assertEquals(today.minusDays(6), sales.from());
        assertEquals(today, sales.to());
        assertEquals(7, sales.days().size());
        assertEquals(3, sales.orders());
        assertAmount("900", sales.revenue());
        assertAmount("300", sales.averageOrderValue());
        assertAmount("200", sales.days().getFirst().revenue());
        assertAmount("0", sales.days().get(1).revenue());
        assertAmount("700", sales.days().getLast().revenue());
        assertEquals(2, sales.days().getLast().orders());
        assertEquals(today, sales.days().getLast().date());
    }

    @Test
    void unpaidAndRefundedOrdersAreNotSales() {
        Product product = fixtures.productWithStock(20);
        CustomerOrderResponse cancelled = sell(product, 5);
        fixtures.order(customer, product, 2);
        sell(product, 1);

        assertEquals(2, dashboardService.getSales(1).orders());
        customerOrderService.cancelOrder(cancelled.getId(), customer.user().getId(), RoleName.CUSTOMER);

        SalesReportResponse sales = dashboardService.getSales(1);
        assertEquals(1, sales.orders());
        assertAmount("100", sales.revenue());
        assertEquals(1, sales.bestSellers().getFirst().units());
    }

    @Test
    void bestSellersAreTheFiveWithTheMostUnits() {
        List<Product> products = List.of(3, 6, 1, 5, 2, 4).stream().map(quantity -> {
            Product product = fixtures.productWithStock(20);
            sell(product, quantity);
            return product;
        }).toList();

        List<SalesReportResponse.BestSeller> best = dashboardService.getSales(30).bestSellers();

        assertEquals(List.of(6L, 5L, 4L, 3L, 2L), best.stream().map(SalesReportResponse.BestSeller::units).toList());
        assertEquals(products.get(1).getId(), best.getFirst().productId());
        assertEquals(products.get(1).getName(), best.getFirst().productName());
        assertAmount("600", best.getFirst().revenue());
    }

    @Test
    void aPeriodWithoutSalesHasNoAverage() {
        SalesReportResponse sales = dashboardService.getSales(30);

        assertEquals(0, sales.orders());
        assertAmount("0", sales.revenue());
        assertNull(sales.averageOrderValue());
        assertEquals(30, sales.days().size());
        assertTrue(sales.bestSellers().isEmpty());
    }

    @Test
    void wasteIsPricedAtWhatEachBatchCostAndSaysWhatItCouldNotPrice() {
        Product costly = fixtures.productWithStock(0);
        Product mixed = fixtures.productWithStock(4); // a batch without a cost
        purchase(costly, 10, "50.50", today.plusDays(9));
        purchase(mixed, 10, "8", today.plusDays(1));

        goTo(today.minusDays(1), LocalTime.NOON);
        inventoryService.recordDamage(costly.getId(), new StockDamageRequest(2, "Dropped", null));
        goTo(today, LocalTime.NOON);
        // All 10 dated units go first, then 3 of the undated ones.
        inventoryService.recordDamage(mixed.getId(), new StockDamageRequest(13, "Power cut", null));
        sell(costly, 1); // a sale is not waste

        WasteReportResponse waste = dashboardService.getWaste(7);
        assertAmount("181", waste.cost());
        assertEquals(15, waste.units());
        assertEquals(3, waste.unitsWithoutCost());
        assertEquals(List.of(costly.getId(), mixed.getId()),
                waste.topProducts().stream().map(WasteReportResponse.WastedProduct::productId).toList());
        assertAmount("101", waste.topProducts().getFirst().cost());
        assertEquals(3, waste.topProducts().getLast().unitsWithoutCost());

        // Yesterday's damage is outside a one-day period.
        assertAmount("80", dashboardService.getWaste(1).cost());
    }

    @Test
    void stockAtRiskSplitsExpiredFromExpiringSoon() {
        // Everything older counts as expired in the far future, so only the change is compared.
        WasteReportResponse before = dashboardService.getWaste(7);
        Product product = fixtures.productWithStock(5);
        fixtures.addBatch(product, 2, today.minusDays(1));
        fixtures.addBatch(product, 3, today);
        fixtures.addBatch(product, 4, today.plusDays(3));
        fixtures.addBatch(product, 6, today.plusDays(4));

        WasteReportResponse after = dashboardService.getWaste(7);

        assertEquals(2, after.expiredUnits() - before.expiredUnits());
        assertEquals(7, after.expiringUnits() - before.expiringUnits());
        assertEquals(3, after.expiringWithinDays());
    }

    @Test
    void theReportsRunAFixedNumberOfQueries() {
        for (int i = 0; i < 4; i++) {
            sell(fixtures.productWithStock(5), 1);
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        dashboardService.getSales(90);
        assertEquals(2, statistics.getPrepareStatementCount());

        statistics.clear();
        dashboardService.getWaste(90);
        assertEquals(2, statistics.getPrepareStatementCount());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void thePeriodDefaultsToThirtyDaysAndIsLimited() throws Exception {
        LocalDate from = today.minus(29, ChronoUnit.DAYS);
        mockMvc.perform(get("/api/dashboard/sales")).andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value(from.toString()))
                .andExpect(jsonPath("$.days.length()").value(30));

        for (String days : List.of("0", "366", "week")) {
            mockMvc.perform(get("/api/dashboard/sales").param("days", days)).andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/dashboard/waste").param("days", days)).andExpect(status().isBadRequest());
        }
    }

    private void purchase(Product product, int quantity, String unitCost, LocalDate expiresOn) {
        inventoryService.purchaseStock(product.getId(),
                new StockPurchaseRequest(quantity, null, null, new BigDecimal(unitCost), expiresOn));
    }
}
