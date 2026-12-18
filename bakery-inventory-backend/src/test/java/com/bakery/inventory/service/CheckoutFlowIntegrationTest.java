package com.bakery.inventory.service;

import com.bakery.inventory.dto.customerorder.CustomerOrderCreateRequest;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.orderitem.OrderItemRequest;
import com.bakery.inventory.dto.payment.PaymentGatewayOrder;
import com.bakery.inventory.dto.payment.PaymentGatewayRefund;
import com.bakery.inventory.dto.payment.PaymentGatewayVerification;
import com.bakery.inventory.dto.payment.PaymentVerificationRequest;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.exception.PaymentRefundRequiredException;
import com.bakery.inventory.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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

    @Autowired private CustomerOrderService customerOrderService;
    @Autowired private PaymentService paymentService;
    @Autowired private InventoryService inventoryService;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private SavedAddressRepository savedAddressRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private SupplierRepository supplierRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryRepository inventoryRepository;
    @Autowired private CustomerOrderRepository customerOrderRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private StockTransactionRepository stockTransactionRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private UserAccount customer;
    private SavedAddress address;

    @BeforeEach
    void setUp() {
        when(paymentGateway.createOrder(anyInt(), any(), any()))
                .thenAnswer(call -> new PaymentGatewayOrder("order_rzp_" + call.getArgument(0), "rzp_test_key"));
        when(paymentGateway.verifyPayment(any(), any(), any(), any(), any()))
                .thenAnswer(call -> new PaymentGatewayVerification(call.getArgument(1), true));
        when(paymentGateway.initiateRefund(any(), any(), any(), any(), any()))
                .thenReturn(new PaymentGatewayRefund("rfnd_test", "processed", true));

        String unique = UUID.randomUUID().toString().substring(0, 8);

        customer = new UserAccount();
        customer.setUsername("it_" + unique);
        customer.setEmail("it_" + unique + "@example.com");
        customer.setPasswordHash("not-used");
        customer.setEmailVerified(true);
        customer.setActive(true);
        customer.setRole(roleRepository.findByName("CUSTOMER").orElseThrow());
        customer = userAccountRepository.save(customer);

        address = new SavedAddress();
        address.setUser(customer);
        address.setLabel("Home");
        address.setAddressLine("1 Test Street");
        address.setCity("Bengaluru");
        address.setState("Karnataka");
        address.setPostalCode("560001");
        address.setLatitude(new BigDecimal("12.97189100"));
        address.setLongitude(new BigDecimal("77.64115100"));
        address.setIsDefault(true);
        address = savedAddressRepository.save(address);
    }

    private Product productWithStock(int quantity) {
        String unique = UUID.randomUUID().toString().substring(0, 8);

        Category category = new Category();
        category.setName("it-cat-" + unique);
        category = categoryRepository.save(category);

        Supplier supplier = new Supplier();
        supplier.setName("it-supplier-" + unique);
        supplier.setIsActive(true);
        supplier = supplierRepository.save(supplier);

        Product product = new Product();
        product.setName("it-product-" + unique);
        product.setPrice(new BigDecimal("100.00"));
        product.setCategory(category);
        product.setSupplier(supplier);
        product.setIsActive(true);
        product = productRepository.save(product);

        Inventory inventory = new Inventory();
        inventory.setProduct(product);
        inventory.setQuantity(quantity);
        inventory.setMinimumStock(0);
        inventoryRepository.save(inventory);

        return product;
    }

    private CustomerOrderResponse order(Product product, int quantity) {
        return customerOrderService.createOrder(customer.getId(), new CustomerOrderCreateRequest(
                "9876543210",
                address.getId(),
                PaymentMethod.CREDIT_CARD,
                List.of(new OrderItemRequest(product.getId(), quantity))
        ));
    }

    private void pay(CustomerOrderResponse order) {
        paymentService.verifyAndConfirmPayment(
                order.getPayment().getId(),
                new PaymentVerificationRequest("pay_" + order.getId(), order.getPayment().getProviderOrderId(), "sig"),
                customer.getId(),
                "CUSTOMER"
        );
    }

    private int stock(Product product) {
        return inventoryRepository.findByProductId(product.getId()).orElseThrow().getQuantity();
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
        lateOrder.setExpiresAt(LocalDateTime.now().minusMinutes(1));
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

        customerOrderService.cancelOrder(paid.getId(), customer.getId(), "CUSTOMER");

        assertEquals(3, stock(product));
        assertEquals(PaymentStatus.REFUNDED, paymentRepository.findByOrderId(paid.getId()).orElseThrow().getPaymentStatus());
        assertTrue(stockTransactionRepository.findByOrderId(paid.getId()).stream()
                .anyMatch(transaction -> transaction.getType() == StockTransactionType.CANCEL && transaction.getQuantity() == 2));
    }
}
