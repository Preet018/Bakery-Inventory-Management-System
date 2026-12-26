package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.inventory.InventoryResponse;
import com.bakery.inventory.dto.inventory.InventorySummaryResponse;
import com.bakery.inventory.dto.inventory.MinimumStockUpdateRequest;
import com.bakery.inventory.dto.inventory.StockLevel;
import com.bakery.inventory.dto.inventory.StockPurchaseRequest;
import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.entity.OrderStatus;
import com.bakery.inventory.entity.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The search boxes, filters and counts the back-office pages use, run against the database. */
@SpringBootTest
@ActiveProfiles("test")
class BackOfficeSearchIntegrationTest {

    private static final PageRequest PAGE = PageRequest.of(0, 20);

    @MockitoBean
    private PaymentGateway paymentGateway;

    @Autowired private TestFixtures fixtures;
    @Autowired private CustomerOrderService customerOrderService;
    @Autowired private InventoryService inventoryService;
    @Autowired private StockTransactionService stockTransactionService;
    @Autowired private ProductService productService;
    @Autowired private SupplierService supplierService;

    @BeforeEach
    void setUp() {
        TestFixtures.acceptAllPayments(paymentGateway);
    }

    @Test
    void orderSearchMatchesNumberCustomerAndProduct() {
        TestFixtures.Customer customer = fixtures.customer();
        Product product = fixtures.productWithStock(10);
        CustomerOrderResponse paid = fixtures.order(customer, product, 1);
        fixtures.pay(customer, paid);
        CustomerOrderResponse unpaid = fixtures.order(customer, product, 1);
        fixtures.order(fixtures.customer(), fixtures.productWithStock(10), 1);

        assertEquals(List.of(paid.getId()), ids(customerOrderService.searchOrders(null, null, "#" + paid.getId(), PAGE).getContent()));
        assertEquals(2, customerOrderService.searchOrders(null, null, customer.user().getUsername().toUpperCase(), PAGE).getTotalElements());
        assertEquals(2, customerOrderService.searchOrders(null, null, product.getName(), PAGE).getTotalElements());

        // Several statuses at once, as the "Placed" tab asks for PLACED and PENDING_PAYMENT together.
        assertEquals(2, customerOrderService.searchOrders(
                List.of(OrderStatus.PLACED, OrderStatus.PENDING_PAYMENT), null, product.getName(), PAGE).getTotalElements());
        assertEquals(List.of(unpaid.getId()), ids(customerOrderService.searchOrders(
                List.of(OrderStatus.PENDING_PAYMENT), null, product.getName(), PAGE).getContent()));

        Map<OrderStatus, Long> counts = customerOrderService.countOrdersByStatus(product.getName());
        assertEquals(1L, counts.get(OrderStatus.PLACED));
        assertEquals(1L, counts.get(OrderStatus.PENDING_PAYMENT));
        assertEquals(0L, counts.get(OrderStatus.DELIVERED));
        assertEquals(OrderStatus.values().length, counts.size());
    }

    @Test
    void inventoryRowsCarryTheirProductAndFilterByStockLevel() {
        Product plenty = fixtures.productWithStock(10);
        Product low = fixtures.productWithStock(3);
        inventoryService.updateMinimumStock(low.getId(), new MinimumStockUpdateRequest(5));

        InventoryResponse row = only(inventoryService.searchInventory(null, plenty.getName(), null, PAGE).getContent());
        assertEquals(plenty.getName(), row.getProductName());
        assertEquals(plenty.getCategory().getId(), row.getCategoryId());
        assertEquals(plenty.getCategory().getName(), row.getCategoryName());

        assertEquals(1, inventoryService.searchInventory(plenty.getCategory().getId(), null, StockLevel.OK, PAGE).getTotalElements());
        assertEquals(0, inventoryService.searchInventory(plenty.getCategory().getId(), null, StockLevel.LOW, PAGE).getTotalElements());
        assertEquals(1, inventoryService.searchInventory(null, low.getName(), StockLevel.LOW, PAGE).getTotalElements());
        assertEquals(1, inventoryService.searchInventory(null, "#" + low.getId(), null, PAGE).getTotalElements());

        // An unpaid checkout holding all three units makes the product out of stock, not low.
        fixtures.order(fixtures.customer(), low, 3);
        assertEquals(0, inventoryService.searchInventory(null, low.getName(), StockLevel.LOW, PAGE).getTotalElements());
        assertEquals(1, inventoryService.searchInventory(null, low.getName(), StockLevel.OUT, PAGE).getTotalElements());

        assertEquals(new InventorySummaryResponse(1, 1, 0, 0, 3, 0), inventoryService.summarizeInventory(null, low.getName()));
        assertEquals(new InventorySummaryResponse(1, 0, 0, 1, 10, 10), inventoryService.summarizeInventory(plenty.getCategory().getId(), null));
    }

    @Test
    void stockHistorySearchMatchesProductNameAndReason() {
        Product product = fixtures.productWithStock(1);
        inventoryService.purchaseStock(product.getId(), new StockPurchaseRequest(4, "Morning delivery " + product.getName(), null, null, null));
        inventoryService.purchaseStock(fixtures.productWithStock(1).getId(), new StockPurchaseRequest(2, "Unrelated delivery", null, null, null));

        assertEquals(1, stockTransactionService.searchTransactions(filter(product.getName().toUpperCase()), PAGE).getTotalElements());
        assertEquals(1, stockTransactionService.searchTransactions(filter("morning delivery " + product.getName()), PAGE).getTotalElements());
    }

    @Test
    void productSearchMatchesNumberNameCategoryAndSupplierAndCanListGivenIds() {
        Product product = fixtures.productWithStock(5);
        Product other = fixtures.productWithStock(5);

        assertEquals(List.of(product.getId()), productIds(productService.searchProducts(null, null, null, "#" + product.getId(), null, PAGE)));
        assertEquals(List.of(product.getId()), productIds(productService.searchProducts(null, null, null, product.getName().toUpperCase(), null, PAGE)));
        assertEquals(List.of(product.getId()), productIds(productService.searchProducts(null, null, null, product.getCategory().getName(), null, PAGE)));
        assertEquals(List.of(product.getId()), productIds(productService.searchProducts(null, null, null, product.getSupplier().getName(), null, PAGE)));

        // ids wins over the other filters: it is how the cart refreshes exactly its own items.
        assertEquals(List.of(product.getId(), other.getId()),
                productIds(productService.searchProducts(null, null, null, "no such text", List.of(other.getId(), product.getId()), PageRequest.of(0, 20, org.springframework.data.domain.Sort.by("id")))));
    }

    @Test
    void supplierSearchMatchesNumberAndName() {
        Product product = fixtures.productWithStock(1);
        Integer supplierId = product.getSupplier().getId();
        String supplierName = product.getSupplier().getName();

        var byNumber = supplierService.searchSuppliers(null, null, "#" + supplierId, PAGE);
        assertEquals(List.of(supplierId), byNumber.getContent().stream().map(s -> s.getId()).toList());
        assertEquals(1, supplierService.searchSuppliers(true, null, supplierName.toUpperCase(), PAGE).getTotalElements());
        assertEquals(0, supplierService.searchSuppliers(false, null, supplierName, PAGE).getTotalElements());
    }

    private static List<Integer> productIds(org.springframework.data.domain.Page<com.bakery.inventory.dto.product.ProductResponse> page) {
        return page.getContent().stream().map(com.bakery.inventory.dto.product.ProductResponse::getId).toList();
    }

    private static StockTransactionFilter filter(String text) {
        return new StockTransactionFilter(null, null, null, null, null, null, text);
    }

    private static List<Integer> ids(List<CustomerOrderResponse> orders) {
        return orders.stream().map(CustomerOrderResponse::getId).toList();
    }

    private static <T> T only(List<T> rows) {
        assertEquals(1, rows.size());
        return rows.getFirst();
    }
}
