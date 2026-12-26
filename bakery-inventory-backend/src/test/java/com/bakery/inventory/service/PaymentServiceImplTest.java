package com.bakery.inventory.service;

import java.time.Clock;
import com.bakery.inventory.entity.RoleName;
import com.bakery.inventory.dto.payment.PaymentGatewayOrder;
import com.bakery.inventory.entity.CustomerOrder;
import com.bakery.inventory.entity.OrderStatus;
import com.bakery.inventory.entity.Payment;
import com.bakery.inventory.entity.PaymentMethod;
import com.bakery.inventory.entity.PaymentStatus;
import com.bakery.inventory.entity.UserAccount;
import com.bakery.inventory.dto.payment.PaymentGatewayRefund;
import com.bakery.inventory.dto.payment.PaymentGatewayVerification;
import com.bakery.inventory.dto.payment.PaymentVerificationRequest;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.PaymentRefundRequiredException;
import com.bakery.inventory.repository.CustomerOrderRepository;
import com.bakery.inventory.repository.PaymentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private InventoryService inventoryService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @Mock
    private EntityManager entityManager;

    @Spy
    private Clock clock = Clock.systemUTC();

    @InjectMocks
    private PaymentServiceImpl paymentService;

    private static final Integer OWNER_ID = 7;

    private CustomerOrder createOrder(
            Integer id,
            OrderStatus status
    ) {
        CustomerOrder order =
                new CustomerOrder();

        UserAccount owner = new UserAccount();
        owner.setId(OWNER_ID);

        order.setId(id);
        order.setUser(owner);
        order.setOrderStatus(status);
        order.setTotalAmount(
                new BigDecimal("500.00")
        );

        return order;
    }

    @Test
    void createPayment_shouldCreatePendingPayment() {
        CustomerOrder order =
                createOrder(
                        100,
                        OrderStatus.PLACED
                );

        PaymentGatewayOrder gatewayOrder =
                new PaymentGatewayOrder(
                        "order_razorpay_123",
                        "rzp_test_key"
                );

        when(customerOrderRepository.findById(100))
                .thenReturn(Optional.of(order));

        when(paymentGateway.createOrder(
                100,
                new BigDecimal("500.00"),
                "INR"
        )).thenReturn(gatewayOrder);

        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        var response =
                paymentService.createPayment(
                        100,
                        PaymentMethod.NETBANKING,
                        new BigDecimal("500.00")
                );

        assertEquals(
                PaymentStatus.PENDING,
                response.getPaymentStatus()
        );

        assertEquals(
                "RAZORPAY",
                response.getProvider()
        );

        assertEquals(
                "order_razorpay_123",
                response.getProviderOrderId()
        );

        assertEquals(
                "rzp_test_key",
                response.getProviderKeyId()
        );

        verify(paymentRepository)
                .save(any(Payment.class));
    }

    @Test
    void markAsFailed_shouldCancelUnpaidOrder() {
        CustomerOrder order =
                createOrder(
                        100,
                        OrderStatus.PENDING_PAYMENT
                );

        Payment payment =
                new Payment();

        payment.setId(1);
        payment.setOrder(order);
        payment.setPaymentStatus(
                PaymentStatus.PENDING
        );

        when(paymentRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(payment));

        when(paymentRepository.save(payment))
                .thenReturn(payment);

        paymentService.markAsFailed(1, OWNER_ID, RoleName.CUSTOMER);

        assertEquals(
                OrderStatus.CANCELLED,
                order.getOrderStatus()
        );

        assertEquals(
                PaymentStatus.FAILED,
                payment.getPaymentStatus()
        );

        verify(customerOrderRepository)
                .save(order);

        verify(paymentRepository)
                .save(payment);
    }

    @Test
    void markAsFailed_shouldRejectPaidPayment() {
        CustomerOrder order =
                createOrder(
                        100,
                        OrderStatus.CONFIRMED
                );

        Payment payment =
                new Payment();

        payment.setId(1);
        payment.setOrder(order);
        payment.setPaymentStatus(
                PaymentStatus.PAID
        );

        when(paymentRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(payment));

        BusinessRuleException exception =
                assertThrows(
                        BusinessRuleException.class,
                        () -> paymentService.markAsFailed(1, OWNER_ID, RoleName.CUSTOMER)
                );

        assertEquals(
                "Paid payment cannot be marked as failed",
                exception.getMessage()
        );

        verify(paymentRepository, never())
                .save(any(Payment.class));
    }

    @Test
    void markAsFailed_shouldRejectAnotherCustomersPayment() {
        Payment payment = new Payment();
        payment.setId(1);
        payment.setOrder(createOrder(100, OrderStatus.PENDING_PAYMENT));
        payment.setPaymentStatus(PaymentStatus.PENDING);

        when(paymentRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(payment));

        assertThrows(
                AccessDeniedException.class,
                () -> paymentService.markAsFailed(1, OWNER_ID + 1, RoleName.CUSTOMER)
        );

        assertEquals(PaymentStatus.PENDING, payment.getPaymentStatus());
        verify(paymentRepository, never()).save(any(Payment.class));
        verifyNoInteractions(inventoryService);
    }

    @Test
    void getPaymentByOrderId_shouldRejectAnotherCustomerButAllowAdmin() {
        Payment payment = new Payment();
        payment.setId(1);
        payment.setOrder(createOrder(100, OrderStatus.PLACED));
        payment.setPaymentStatus(PaymentStatus.PAID);

        when(paymentRepository.findByOrderId(100))
                .thenReturn(Optional.of(payment));

        assertThrows(
                AccessDeniedException.class,
                () -> paymentService.getPaymentByOrderId(100, OWNER_ID + 1, RoleName.CUSTOMER)
        );

        assertEquals(1, paymentService.getPaymentByOrderId(100, OWNER_ID + 1, RoleName.ADMIN).getId());
    }

    private Payment capturedPaymentFor(CustomerOrder order, PaymentStatus status) {
        Payment payment = new Payment();
        payment.setId(1);
        payment.setOrder(order);
        payment.setPaymentStatus(status);
        payment.setProviderOrderId("order_rzp_1");
        payment.setAmount(new BigDecimal("500.00"));
        payment.setCurrency("INR");

        when(paymentRepository.findByIdForUpdate(1)).thenReturn(Optional.of(payment));
        when(paymentGateway.verifyPayment("order_rzp_1", "pay_1", "sig", new BigDecimal("500.00"), "INR"))
                .thenReturn(new PaymentGatewayVerification("pay_1", true));

        return payment;
    }

    private static PaymentVerificationRequest verification() {
        return new PaymentVerificationRequest("pay_1", "order_rzp_1", "sig");
    }

    @Test
    void verifyAndConfirmPayment_shouldPlaceOrderWhenStockIsSold() {
        CustomerOrder order = createOrder(100, OrderStatus.PENDING_PAYMENT);
        Payment payment = capturedPaymentFor(order, PaymentStatus.PENDING);

        when(inventoryService.sellOrderStock(order)).thenReturn(true);

        paymentService.verifyAndConfirmPayment(1, verification(), OWNER_ID, RoleName.CUSTOMER);

        assertEquals(PaymentStatus.PAID, payment.getPaymentStatus());
        assertEquals("pay_1", payment.getProviderPaymentId());
        assertEquals(OrderStatus.PLACED, order.getOrderStatus());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void verifyAndConfirmPayment_shouldRecordRefundWhenHeldStockIsGone() {
        CustomerOrder order = createOrder(100, OrderStatus.PENDING_PAYMENT);
        Payment payment = capturedPaymentFor(order, PaymentStatus.PENDING);

        when(inventoryService.sellOrderStock(order)).thenReturn(false);

        assertThrows(PaymentRefundRequiredException.class,
                () -> paymentService.verifyAndConfirmPayment(1, verification(), OWNER_ID, RoleName.CUSTOMER));

        // Saved before the exception; the method is marked to commit despite it.
        assertEquals(PaymentStatus.REQUIRES_REFUND, payment.getPaymentStatus());
        assertEquals("pay_1", payment.getProviderPaymentId());
        assertEquals(OrderStatus.CANCELLED, order.getOrderStatus());
        verify(paymentRepository).save(payment);
        verify(eventPublisher).publishEvent(new RefundRequestedEvent(100, OrderEmail.Type.PAID_TOO_LATE));
    }

    @Test
    void verifyAndConfirmPayment_shouldRefundCaptureForAlreadyCancelledOrder() {
        CustomerOrder order = createOrder(100, OrderStatus.CANCELLED);
        Payment payment = capturedPaymentFor(order, PaymentStatus.FAILED);

        assertThrows(PaymentRefundRequiredException.class,
                () -> paymentService.verifyAndConfirmPayment(1, verification(), OWNER_ID, RoleName.CUSTOMER));

        assertEquals(PaymentStatus.REQUIRES_REFUND, payment.getPaymentStatus());
        verify(inventoryService, never()).sellOrderStock(any());
        verify(eventPublisher).publishEvent(new RefundRequestedEvent(100, OrderEmail.Type.PAID_TOO_LATE));
    }

    @Test
    void refundPayment_shouldRefundPaymentAwaitingRefund() {
        CustomerOrder order = createOrder(100, OrderStatus.CANCELLED);

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setPaymentStatus(PaymentStatus.REQUIRES_REFUND);
        payment.setProviderPaymentId("pay_1");
        payment.setAmount(new BigDecimal("500.00"));
        payment.setCurrency("INR");

        when(paymentRepository.findByOrderIdForUpdate(100)).thenReturn(Optional.of(payment));
        when(paymentGateway.initiateRefund(eq("pay_1"), eq(new BigDecimal("500.00")), eq("INR"), any(), any()))
                .thenReturn(new PaymentGatewayRefund("rfnd_1", "processed", true));
        when(paymentRepository.save(payment)).thenReturn(payment);

        paymentService.refundPayment(100);

        assertEquals(PaymentStatus.REFUNDED, payment.getPaymentStatus());
    }
}
