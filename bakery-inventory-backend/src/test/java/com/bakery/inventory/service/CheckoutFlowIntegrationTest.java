package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.payment.PaymentGatewayVerification;
import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.exception.PaymentRefundRequiredException;
import com.bakery.inventory.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Runs checkout and payment through real transactions on the test database, because what matters here
 * (row locks, isolation, commit-despite-exception, after-commit refunds) can't be shown with mocks.
 */
@SpringBootTest
@ActiveProfiles("test")
class CheckoutFlowIntegrationTest {

    @MockitoBean
    private PaymentGateway paymentGateway;

    @Autowired private TestFixtures fixtures;
    @Autowired private CustomerOrderService customerOrderService;
    @Autowired private InventoryService inventoryService;
    @Autowired private PaymentService paymentService;
    @Autowired private InventoryRepository inventoryRepository;
    @Autowired private CustomerOrderRepository customerOrderRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private StockTransactionService stockTransactionService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private TestFixtures.Customer customer;

    @BeforeEach
    void setUp() {
        TestFixtures.acceptAllPayments(paymentGateway);
        customer = fixtures.customer();
    }

    private Product productWithStock(int quantity) {
        return fixtures.productWithStock(quantity);
    }

    private CustomerOrderResponse order(Product product, int quantity) {
        return fixtures.order(customer, product, quantity);
    }

    private void pay(CustomerOrderResponse order) {
        fixtures.pay(customer, order);
    }

    private int stock(Product product) {
        return inventoryRepository.findByProductId(product.getId()).orElseThrow().getQuantity();
    }

    @Test
    void timestampsAreStoredInUtc() {
        CustomerOrderResponse order = order(productWithStock(1), 1);

        LocalDateTime stored = jdbcTemplate.queryForObject(
                "SELECT created_at FROM customer_order WHERE id = ?", LocalDateTime.class, order.getId());

        // DATETIME keeps whole seconds (MySQL rounds), so allow one second either way.
        long drift = Duration.between(order.getCreatedAt(), stored.toInstant(ZoneOffset.UTC)).abs().toMillis();
        assertTrue(drift <= 1000, "stored " + stored + " vs " + order.getCreatedAt());

        long holdMinutes = Duration.between(Instant.now(), order.getExpiresAt()).toMinutes();
        assertTrue(holdMinutes >= 14 && holdMinutes <= 15);
    }

    @Test
    void datasourceUsesReadCommitted() {
        assertEquals("READ-COMMITTED", jdbcTemplate.queryForObject("SELECT @@transaction_isolation", String.class));
    }

    @Test
    void unpaidOrdersHoldStockUntilPaidAndBlockOverselling() {
        Product product = productWithStock(3);

        CustomerOrderResponse first = order(product, 2);

        assertThrows(InsufficientStockException.class, () -> order(product, 2));

        var inventory = inventoryService.getInventoryByProductId(product.getId());
        assertEquals(3, inventory.getQuantity());
        assertEquals(2, inventory.getReservedQuantity());
        assertEquals(1, inventory.getAvailableQuantity());

        pay(first);

        assertEquals(OrderStatus.PLACED, customerOrderRepository.findById(first.getId()).orElseThrow().getOrderStatus());
        assertEquals(1, stock(product));
        assertEquals(1, inventoryService.getInventoryByProductId(product.getId()).getAvailableQuantity());
    }

    @Test
    void concurrentCheckoutsNeverSellMoreThanTheStock() throws Exception {
        Product product = productWithStock(2);
        int buyers = 6;

        ExecutorService pool = Executors.newFixedThreadPool(buyers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();

        for (int i = 0; i < buyers; i++) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    order(product, 1);
                    return true;
                } catch (InsufficientStockException soldOut) {
                    return false;
                }
            }));
        }

        start.countDown();

        int succeeded = 0;
        for (Future<Boolean> result : results) {
            if (result.get(30, TimeUnit.SECONDS)) {
                succeeded++;
            }
        }
        pool.shutdown();

        assertEquals(2, succeeded);
        assertEquals(0, inventoryService.getInventoryByProductId(product.getId()).getAvailableQuantity());
    }

    @Test
    void latePaymentForSoldOutItemIsSavedAsRefundAndRefundedAfterCommit() {
        Product product = productWithStock(2);

        CustomerOrderResponse late = order(product, 2);

        CustomerOrder lateOrder = customerOrderRepository.findById(late.getId()).orElseThrow();
        lateOrder.setExpiresAt(Instant.now().minusSeconds(60));
        customerOrderRepository.save(lateOrder);

        order(product, 2);

        assertThrows(PaymentRefundRequiredException.class, () -> pay(late));

        Payment payment = paymentRepository.findByOrderId(late.getId()).orElseThrow();
        assertEquals(PaymentStatus.REFUNDED, payment.getPaymentStatus());
        assertEquals(OrderStatus.CANCELLED, customerOrderRepository.findById(late.getId()).orElseThrow().getOrderStatus());
        assertEquals(2, stock(product));
        verify(paymentGateway, times(1)).initiateRefund(eq("pay_" + late.getId()), any(), any(), any(), any());
    }

    @Test
    void cancellingPaidOrderRestocksAndRefundsAfterCommit() {
        Product product = productWithStock(3);

        CustomerOrderResponse paid = order(product, 2);
        pay(paid);
        assertEquals(1, stock(product));

        customerOrderService.cancelOrder(paid.getId(), customer.user().getId(), RoleName.CUSTOMER);

        assertEquals(3, stock(product));
        assertEquals(PaymentStatus.REFUNDED, paymentRepository.findByOrderId(paid.getId()).orElseThrow().getPaymentStatus());
        var restock = stockTransactionService.searchTransactions(
                new StockTransactionFilter(null, null, paid.getId(), StockTransactionType.CANCEL, null, null, null),
                PageRequest.of(0, 10));
        assertEquals(1, restock.getTotalElements());
        assertEquals(2, restock.getContent().getFirst().getQuantity());
    }

    /** Runs {@code other} on another thread while the browser's payment check holds the payment's lock. */
    private Future<?> payWhile(CustomerOrderResponse order, Runnable other) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        List<Future<?>> started = new ArrayList<>();

        when(paymentGateway.verifyPayment(any(), any(), any(), any(), any())).thenAnswer(call -> {
            started.add(executor.submit(other));
            Thread.sleep(700); // long enough for the other thread to read what it can and wait for the lock
            return new PaymentGatewayVerification(call.getArgument(1), true);
        });

        try {
            pay(order);
        } finally {
            executor.shutdown();
        }
        return started.getFirst();
    }

    @Test
    void browserAndWebhookConfirmingTogetherKeepTheOrderAndTheMoney() throws Exception {
        Product product = productWithStock(5);
        CustomerOrderResponse order = order(product, 2);

        payWhile(order, () -> paymentService.processWebhookPaymentCaptured(
                order.getPayment().getProviderOrderId(), "pay_" + order.getId())).get(20, TimeUnit.SECONDS);

        assertEquals(PaymentStatus.PAID, paymentRepository.findByOrderId(order.getId()).orElseThrow().getPaymentStatus());
        assertEquals(OrderStatus.PLACED, customerOrderRepository.findById(order.getId()).orElseThrow().getOrderStatus());
        assertEquals(3, stock(product));
        verify(paymentGateway, never()).initiateRefund(any(), any(), any(), any(), any());
    }

    @Test
    void anOrderCancelledWhileItIsBeingPaidIsRefunded() {
        Product product = productWithStock(5);
        CustomerOrderResponse order = order(product, 2);

        // The cancellation only needs the order, so it finishes while the payment is still being checked.
        assertThrows(PaymentRefundRequiredException.class, () -> payWhile(order,
                () -> customerOrderService.cancelOrder(order.getId(), customer.user().getId(), RoleName.CUSTOMER)));

        assertEquals(PaymentStatus.REFUNDED, paymentRepository.findByOrderId(order.getId()).orElseThrow().getPaymentStatus());
        assertEquals(OrderStatus.CANCELLED, customerOrderRepository.findById(order.getId()).orElseThrow().getOrderStatus());
        assertEquals(5, stock(product));
    }
}
