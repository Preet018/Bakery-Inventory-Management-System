package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.orderitem.OrderItemRequest;
import com.bakery.inventory.entity.Product;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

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

    @Test
    void orderListsRunTheSameQueriesForTwoOrEightOrders() {
        TestFixtures.Customer customer = fixtures.customer();
        Integer userId = customer.user().getId();
        Product first = fixtures.productWithStock(100);
        Product second = fixtures.productWithStock(100);

        placeOrders(customer, first, second, 2);
        long forTwo = statementsFor(() -> customerOrderService.getOrdersByUserId(userId, userId, "ADMIN"));

        placeOrders(customer, first, second, 6);
        long forEight = statementsFor(() -> customerOrderService.getOrdersByUserId(userId, userId, "ADMIN"));

        // user existence check + orders with user and payment + all their items with products
        assertEquals(3, forEight);
        assertEquals(forTwo, forEight);

        var orders = customerOrderService.getOrdersByUserId(userId, userId, "ADMIN");
        assertEquals(8, orders.size());
        assertNotNull(orders.getFirst().getPayment());
        assertTrue(orders.stream().flatMap(order -> order.getItems().stream()).allMatch(item -> item.getProductName() != null));

        assertEquals(2, statementsFor(customerOrderService::getAllOrders));
    }

    @Test
    void catalogInventoryHistoryAndUserListsUseFixedQueries() {
        TestFixtures.Customer customer = fixtures.customer();
        Product first = fixtures.productWithStock(5);
        Product second = fixtures.productWithStock(0);
        placeOrders(customer, first, fixtures.productWithStock(5), 2);

        // products + images + inventory rows + stock holds
        assertEquals(4, statementsFor(productService::getAllProducts));

        // inventory rows + stock holds
        assertEquals(2, statementsFor(inventoryService::getAllInventory));
        assertEquals(2, statementsFor(inventoryService::getLowStockProducts));
        assertEquals(2, statementsFor(inventoryService::getOutOfStockProducts));
        assertTrue(inventoryService.getOutOfStockProducts().stream().anyMatch(row -> row.getProductId().equals(second.getId())));
        assertTrue(inventoryService.getLowStockProducts().stream().noneMatch(row -> row.getProductId().equals(first.getId())));

        assertEquals(1, statementsFor(stockTransactionService::getAllTransactions));
        assertTrue(stockTransactionService.getAllTransactions().stream().allMatch(row -> row.getProductName() != null));

        assertEquals(1, statementsFor(userAccountService::getAllUsers));
        assertEquals(1, statementsFor(userAccountService::getInventoryManagers));
    }
}
