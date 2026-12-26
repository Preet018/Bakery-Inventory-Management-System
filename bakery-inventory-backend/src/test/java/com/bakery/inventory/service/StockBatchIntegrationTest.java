package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.inventory.*;
import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.dto.stocktransaction.StockTransactionResponse;
import com.bakery.inventory.entity.OrderStatus;
import com.bakery.inventory.entity.Product;
import com.bakery.inventory.entity.RoleName;
import com.bakery.inventory.entity.StockBatch;
import com.bakery.inventory.entity.StockTransactionType;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.exception.PaymentRefundRequiredException;
import com.bakery.inventory.exception.ResourceNotFoundException;
import com.bakery.inventory.repository.SupplierRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Stock kept per delivery: what sells first, what stops selling, and where returned units go. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StockBatchIntegrationTest {

    @MockitoBean
    private PaymentGateway paymentGateway;

    @Autowired private MockMvc mockMvc;
    @Autowired private TestFixtures fixtures;
    @Autowired private InventoryService inventoryService;
    @Autowired private ProductService productService;
    @Autowired private CustomerOrderService customerOrderService;
    @Autowired private StockTransactionService stockTransactionService;
    @Autowired private SupplierRepository supplierRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    private Product product;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        TestFixtures.acceptAllPayments(paymentGateway);
        product = fixtures.productWithStock(0);
        today = LocalDate.now(clock);
    }

    @AfterEach
    void batchesAlwaysAddUpToTheTotal() {
        assertEquals(
                jdbcTemplate.queryForObject("SELECT quantity FROM inventory WHERE product_id = ?", Integer.class, product.getId()),
                jdbcTemplate.queryForObject("SELECT COALESCE(SUM(b.quantity), 0) FROM stock_batch b JOIN inventory i ON i.id = b.inventory_id "
                        + "WHERE i.product_id = ?", Integer.class, product.getId())
        );
    }

    private int left(StockBatch batch) {
        return jdbcTemplate.queryForObject("SELECT quantity FROM stock_batch WHERE id = ?", Integer.class, batch.getId());
    }

    private void expire(StockBatch batch) {
        jdbcTemplate.update("UPDATE stock_batch SET expires_on = ? WHERE id = ?", today.minusDays(1).toString(), batch.getId());
    }

    /** The product's changes, oldest first. */
    private List<StockTransactionResponse> history() {
        return stockTransactionService.searchTransactions(
                new StockTransactionFilter(product.getId(), null, null, null, null, null, null),
                PageRequest.of(0, 20, Sort.by("id"))).getContent();
    }

    private int availableInShop() {
        return productService.getProductById(product.getId()).getAvailableQuantity();
    }

    @Test
    void salesUseTheEarliestExpiryFirstAndACancelledOrderGoesBackToTheSameBatches() {
        StockBatch undated = fixtures.addBatch(product, 5, null);
        StockBatch later = fixtures.addBatch(product, 5, today.plusDays(9));
        StockBatch sooner = fixtures.addBatch(product, 3, today.plusDays(2));

        TestFixtures.Customer customer = fixtures.customer();
        CustomerOrderResponse order = fixtures.order(customer, product, 4);
        fixtures.pay(customer, order);

        assertEquals(List.of(0, 4, 5), List.of(left(sooner), left(later), left(undated)));
        assertEquals(List.of(sooner.getId(), later.getId()), history().stream().map(StockTransactionResponse::getBatchId).toList());

        customerOrderService.cancelOrder(order.getId(), customer.user().getId(), RoleName.CUSTOMER);

        assertEquals(List.of(3, 5, 5), List.of(left(sooner), left(later), left(undated)));
        assertEquals(13, inventoryService.getInventoryByProductId(product.getId()).getQuantity());
    }

    @Test
    void anOrderPaidBeforeBatchesExistedGoesBackWithoutAnExpiryDate() {
        StockBatch dated = fixtures.addBatch(product, 5, today.plusDays(2));
        TestFixtures.Customer customer = fixtures.customer();
        CustomerOrderResponse order = fixtures.order(customer, product, 2);
        fixtures.pay(customer, order);
        jdbcTemplate.update("UPDATE stock_transaction SET batch_id = NULL WHERE order_id = ?", order.getId());

        customerOrderService.cancelOrder(order.getId(), customer.user().getId(), RoleName.CUSTOMER);

        assertEquals(3, left(dated));
        List<StockBatchResponse> batches = inventoryService.getBatches(product.getId(), null, null, PageRequest.of(0, 20)).getContent();
        assertEquals(2, batches.size());
        assertNull(batches.getLast().expiresOn());
        assertEquals(2, batches.getLast().quantity());
    }

    @Test
    void expiredUnitsStopSellingEverywhereButStayInStock() {
        fixtures.addBatch(product, 4, today.minusDays(1));
        fixtures.addBatch(product, 2, today);

        InventoryResponse inventory = inventoryService.getInventoryByProductId(product.getId());
        assertEquals(6, inventory.getQuantity());
        assertEquals(4, inventory.getExpiredQuantity());
        assertEquals(2, inventory.getAvailableQuantity());
        assertEquals(2, availableInShop());

        InventorySummaryResponse summary = inventoryService.summarizeInventory(null, product.getName());
        assertEquals(6, summary.totalUnits());
        assertEquals(2, summary.availableUnits());

        TestFixtures.Customer customer = fixtures.customer();
        assertThrows(InsufficientStockException.class, () -> fixtures.order(customer, product, 3));
        fixtures.pay(customer, fixtures.order(customer, product, 2));

        // Only expired units are left, so the product counts as sold out.
        assertEquals(1, inventoryService.searchInventory(null, product.getName(), StockLevel.OUT, PageRequest.of(0, 20)).getTotalElements());
        assertEquals(1, inventoryService.summarizeInventory(null, product.getName()).outOfStock());
    }

    @Test
    void anOrderIsRefundedWhenItsUnitsExpireBeforeItIsPaid() {
        StockBatch batch = fixtures.addBatch(product, 2, today);
        TestFixtures.Customer customer = fixtures.customer();
        CustomerOrderResponse order = fixtures.order(customer, product, 2);

        expire(batch);

        assertThrows(PaymentRefundRequiredException.class, () -> fixtures.pay(customer, order));
        assertEquals(OrderStatus.CANCELLED.name(),
                jdbcTemplate.queryForObject("SELECT order_status FROM customer_order WHERE id = ?", String.class, order.getId()));
        assertEquals(2, left(batch));
    }

    @Test
    @WithMockUser(username = "baker", roles = "INVENTORY_MANAGER")
    void aDeliveryKeepsItsSupplierCostAndExpiryDate() throws Exception {
        Integer supplierId = product.getSupplier().getId();
        LocalDate expiresOn = today.plusDays(3);

        mockMvc.perform(post("/api/inventory/" + product.getId() + "/purchase").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":6,\"supplierId\":" + supplierId + ",\"unitCost\":42.50,\"expiresOn\":\"" + expiresOn + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(6));

        mockMvc.perform(get("/api/inventory/batches").param("productId", product.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantity").value(6))
                .andExpect(jsonPath("$.content[0].supplierName").value(product.getSupplier().getName()))
                .andExpect(jsonPath("$.content[0].unitCost").value(42.5))
                .andExpect(jsonPath("$.content[0].expiresOn").value(expiresOn.toString()))
                .andExpect(jsonPath("$.content[0].daysLeft").value(3));

        // The day itself is stored, not the day before or after it in another time zone.
        assertEquals(expiresOn.toString(), jdbcTemplate.queryForObject(
                "SELECT DATE_FORMAT(b.expires_on, '%Y-%m-%d') FROM stock_batch b JOIN inventory i ON i.id = b.inventory_id WHERE i.product_id = ?",
                String.class, product.getId()));
    }

    @Test
    void aDeliveryWithWrongDetailsIsRefused() {
        Integer supplierId = product.getSupplier().getId();
        assertThrows(BusinessRuleException.class, () -> inventoryService.purchaseStock(product.getId(),
                new StockPurchaseRequest(5, null, null, null, today.minusDays(1))));
        assertThrows(ResourceNotFoundException.class, () -> inventoryService.purchaseStock(product.getId(),
                new StockPurchaseRequest(5, null, Integer.MAX_VALUE, null, null)));

        supplierRepository.findById(supplierId).ifPresent(supplier -> {
            supplier.setIsActive(false);
            supplierRepository.save(supplier);
        });
        assertThrows(BusinessRuleException.class, () -> inventoryService.purchaseStock(product.getId(),
                new StockPurchaseRequest(5, null, supplierId, BigDecimal.TEN, null)));

        assertEquals(0, inventoryService.getInventoryByProductId(product.getId()).getQuantity());
        assertTrue(history().isEmpty());
    }

    @Test
    void theExpiringListShowsExpiredAndSoonOnlyEarliestFirst() {
        StockBatch soon = fixtures.addBatch(product, 1, today.plusDays(3));
        StockBatch expired = fixtures.addBatch(product, 1, today.minusDays(2));
        fixtures.addBatch(product, 1, today.plusDays(4));
        fixtures.addBatch(product, 1, null);

        List<StockBatchResponse> expiring = inventoryService.getBatches(product.getId(), 3, null, PageRequest.of(0, 20)).getContent();

        assertEquals(List.of(expired.getId(), soon.getId()), expiring.stream().map(StockBatchResponse::id).toList());
        assertEquals(List.of(-2L, 3L), expiring.stream().map(StockBatchResponse::daysLeft).toList());
    }

    @Test
    void batchesCanBeSearchedByNumberProductOrSupplier() {
        StockBatch undated = fixtures.addBatch(product, 1, null);
        inventoryService.purchaseStock(product.getId(),
                new StockPurchaseRequest(2, null, product.getSupplier().getId(), null, null));

        // One batch has no supplier; it must still be found by its product.
        assertEquals(2, search(product.getName().toUpperCase()));
        assertEquals(1, search(product.getSupplier().getName()));
        assertTrue(inventoryService.getBatches(product.getId(), null, "#" + undated.getId(), PageRequest.of(0, 20)).getContent().stream()
                .anyMatch(batch -> batch.id().equals(undated.getId())));
    }

    private long search(String text) {
        return inventoryService.getBatches(null, null, text, PageRequest.of(0, 20)).getTotalElements();
    }

    @Test
    @WithMockUser(username = "baker", roles = "INVENTORY_MANAGER")
    void writingOffABatchTakesAllOfItOnceAndRecordsWho() throws Exception {
        StockBatch expired = fixtures.addBatch(product, 4, today.minusDays(1));
        fixtures.addBatch(product, 2, today.plusDays(5));

        mockMvc.perform(post("/api/inventory/batches/" + expired.getId() + "/write-off"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.expiredQuantity").value(0))
                .andExpect(jsonPath("$.availableQuantity").value(2));

        StockTransactionResponse change = history().getFirst();
        assertEquals(StockTransactionType.DAMAGE, change.getType());
        assertEquals(-4, change.getQuantity());
        assertEquals(expired.getId(), change.getBatchId());
        assertEquals("baker", change.getChangedBy());
        assertTrue(change.getReason().contains("expired " + today.minusDays(1)));

        // A second click finds nothing left to take.
        mockMvc.perform(post("/api/inventory/batches/" + expired.getId() + "/write-off")).andExpect(status().isNotFound());
        assertEquals(1, history().size());
    }

    @Test
    void unitsHeldByAnUnpaidOrderCanNotBeTakenButExpiredOnesCan() {
        StockBatch expired = fixtures.addBatch(product, 3, today.minusDays(1));
        StockBatch fresh = fixtures.addBatch(product, 5, today.plusDays(5));
        fixtures.order(fixtures.customer(), product, 4);

        assertThrows(InsufficientStockException.class, () -> inventoryService.writeOffBatch(fresh.getId()));
        assertThrows(InsufficientStockException.class,
                () -> inventoryService.recordDamage(product.getId(), new StockDamageRequest(2, null, fresh.getId())));

        inventoryService.writeOffBatch(expired.getId());
        inventoryService.recordDamage(product.getId(), new StockDamageRequest(1, null, fresh.getId()));

        assertEquals(4, left(fresh));
        assertEquals(0, availableInShop());
    }

    @Test
    void damageAndReturnsCanNameTheBatchAndARecountUsesTheOneSellingNext() {
        StockBatch sooner = fixtures.addBatch(product, 3, today.plusDays(1));
        StockBatch later = fixtures.addBatch(product, 5, today.plusDays(8));

        inventoryService.recordDamage(product.getId(), new StockDamageRequest(2, "Dropped", later.getId()));
        inventoryService.returnStock(product.getId(), new SupplierReturnRequest(1, "Wrong size", later.getId()));
        assertEquals(List.of(3, 2), List.of(left(sooner), left(later)));

        assertThrows(InsufficientStockException.class,
                () -> inventoryService.recordDamage(product.getId(), new StockDamageRequest(3, null, later.getId())));

        // Without a batch: earliest expiry first.
        inventoryService.recordDamage(product.getId(), new StockDamageRequest(1, null, null));
        assertEquals(List.of(2, 2), List.of(left(sooner), left(later)));

        inventoryService.adjustStock(product.getId(), new StockAdjustmentRequest(7, "Recount"));
        assertEquals(List.of(5, 2), List.of(left(sooner), left(later)));

        inventoryService.adjustStock(product.getId(), new StockAdjustmentRequest(1, "Recount"));
        assertEquals(List.of(0, 1), List.of(left(sooner), left(later)));
    }
}
