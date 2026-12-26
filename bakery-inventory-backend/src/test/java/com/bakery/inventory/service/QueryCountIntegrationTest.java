package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.inventory.StockLevel;
import com.bakery.inventory.dto.orderitem.OrderItemRequest;
import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.entity.OrderStatus;
import com.bakery.inventory.entity.Product;
import com.bakery.inventory.entity.StockTransactionType;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards against N+1 queries: list endpoints must run a fixed number of SQL statements
 * no matter how many rows they return.
 */
@SpringBootTest
@ActiveProfiles("test")
class QueryCountIntegrationTest {

    @MockitoBean
    private PaymentGateway paymentGateway;

    @Autowired private TestFixtures fixtures;
    @Autowired private CustomerOrderService customerOrderService;
    @Autowired private ProductService productService;
    @Autowired private InventoryService inventoryService;
    @Autowired private StockTransactionService stockTransactionService;
    @Autowired private UserAccountService userAccountService;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void setUp() {
        TestFixtures.acceptAllPayments(paymentGateway);
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    private long statementsFor(Supplier<?> call) {
        statistics.clear();
        call.get();
        return statistics.getPrepareStatementCount();
    }

    private void placeOrders(TestFixtures.Customer customer, Product first, Product second, int count) {
        for (int i = 0; i < count; i++) {
            CustomerOrderResponse order = fixtures.order(customer, List.of(
                    new OrderItemRequest(first.getId(), 1),
                    new OrderItemRequest(second.getId(), 1)
            ));
            if (i % 2 == 0) {
                fixtures.pay(customer, order);
            }
        }
    }

    // Page size 1 with at least two matching rows guarantees Spring Data also runs the COUNT query.
    private static final PageRequest ONE = PageRequest.of(0, 1);

    @Test
    void orderPagesRunAFixedNumberOfQueries() {
        TestFixtures.Customer customer = fixtures.customer();
        Integer userId = customer.user().getId();
        Product first = fixtures.productWithStock(100);
        Product second = fixtures.productWithStock(100);

        placeOrders(customer, first, second, 8);

        // orders with user and payment + count + all their items with products
        assertEquals(3, statementsFor(() -> customerOrderService.searchOrders(null, userId, null, ONE)));
        assertEquals(3, statementsFor(() -> customerOrderService.searchOrders(null, null, null, ONE)));
        assertEquals(3, statementsFor(() -> customerOrderService.getMyOrders(userId, ONE)));
        assertEquals(3, statementsFor(() -> customerOrderService.searchOrders(
                List.of(OrderStatus.PLACED, OrderStatus.PENDING_PAYMENT), null, first.getName(), ONE)));
        assertEquals(1, statementsFor(() -> customerOrderService.countOrdersByStatus(first.getName())));

        var page = customerOrderService.searchOrders(null, userId, null, PageRequest.of(0, 5));
        assertEquals(5, page.getContent().size());
        assertEquals(8, page.getTotalElements());
        assertNotNull(page.getContent().getFirst().getPayment());
        assertTrue(page.getContent().stream().flatMap(order -> order.getItems().stream()).allMatch(item -> item.getProductName() != null));

        // The customer's own list leaves out the four unpaid checkouts.
        assertEquals(4, customerOrderService.getMyOrders(userId, PageRequest.of(0, 20)).getTotalElements());
        assertEquals(4, customerOrderService.searchOrders(List.of(OrderStatus.PENDING_PAYMENT), userId, null, PageRequest.of(0, 20)).getTotalElements());
    }

    @Test
    void catalogInventoryHistoryAndManagerPagesRunAFixedNumberOfQueries() {
        TestFixtures.Customer customer = fixtures.customer();
        Product first = fixtures.productWithStock(5);
        fixtures.productWithStock(0);
        placeOrders(customer, first, fixtures.productWithStock(5), 2);

        // products + count + images + inventory rows + expired units + stock holds
        assertEquals(6, statementsFor(() -> productService.searchProducts(null, null, null, null, null, ONE)));
        assertEquals(6, statementsFor(() -> productService.searchProducts(null, true, null, "it-product", null, ONE)));
        assertEquals(6, statementsFor(() -> productService.searchProducts(null, null, null, null, List.of(first.getId(), first.getId() + 1), ONE)));

        // inventory rows + count + expired units + stock holds
        assertEquals(4, statementsFor(() -> inventoryService.getAllInventory(ONE)));
        assertEquals(4, statementsFor(() -> inventoryService.getLowStockProducts(ONE)));
        assertEquals(4, statementsFor(() -> inventoryService.getOutOfStockProducts(ONE)));
        assertEquals(4, statementsFor(() -> inventoryService.searchInventory(null, "it-product", StockLevel.OK, ONE)));
        assertEquals(1, statementsFor(() -> inventoryService.summarizeInventory(null, "it-product")));

        // batches with products and suppliers + count
        assertEquals(2, statementsFor(() -> inventoryService.getBatches(null, null, "it-product", ONE)));

        // transactions with products + count
        assertEquals(2, statementsFor(() -> stockTransactionService.searchTransactions(ANY_TRANSACTION, ONE)));
        assertEquals(2, statementsFor(() -> stockTransactionService.searchTransactions(
                new StockTransactionFilter(null, null, null, null, null, null, "it-product"),
                PageRequest.of(0, 1, Sort.by("inventory.product.name")))));

        assertTrue(statementsFor(() -> userAccountService.getInventoryManagers(ONE)) <= 2);
    }

    private static final StockTransactionFilter ANY_TRANSACTION = new StockTransactionFilter(null, null, null, null, null, null, null);

    @Test
    void filtersNarrowTheResults() {
        TestFixtures.Customer customer = fixtures.customer();
        Product product = fixtures.productWithStock(5);
        Product soldOut = fixtures.productWithStock(0);
        placeOrders(customer, product, fixtures.productWithStock(5), 2);

        var byName = productService.searchProducts(null, true, product.getName().toUpperCase(), null, null, PageRequest.of(0, 20));
        assertEquals(1, byName.getTotalElements());
        assertEquals(product.getId(), byName.getContent().getFirst().getId());

        assertTrue(inventoryService.getOutOfStockProducts(PageRequest.of(0, 100)).getContent().stream()
                .anyMatch(row -> row.getProductId().equals(soldOut.getId())));

        var sales = stockTransactionService.searchTransactions(
                new StockTransactionFilter(product.getId(), null, null, StockTransactionType.SALE, LocalDate.now(ZoneOffset.UTC), LocalDate.now(ZoneOffset.UTC), null),
                PageRequest.of(0, 20));
        assertEquals(1, sales.getTotalElements());
        assertEquals(product.getName(), sales.getContent().getFirst().getProductName());
    }
}
