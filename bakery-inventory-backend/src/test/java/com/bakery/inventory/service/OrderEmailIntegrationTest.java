package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.payment.PaymentGatewayRefund;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.PaymentRefundRequiredException;
import com.bakery.inventory.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Order emails go out after the commit and on another thread, so this runs the real services with a mocked mail server. */
@SpringBootTest
@ActiveProfiles("test")
class OrderEmailIntegrationTest {

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private JavaMailSender mailSender;

    @Autowired private TestFixtures fixtures;
    @Autowired private CustomerOrderService customerOrderService;
    @Autowired private PaymentService paymentService;
    @Autowired private CustomerOrderRepository customerOrderRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private TestFixtures.Customer customer;
    private Product product;

    @BeforeEach
    void setUp() {
        TestFixtures.acceptAllPayments(paymentGateway);
        customer = fixtures.customer();
        product = fixtures.productWithStock(10);
    }

    private CustomerOrderResponse paidOrder() {
        CustomerOrderResponse order = fixtures.order(customer, product, 2);
        fixtures.pay(customer, order);
        return order;
    }

    private void moveTo(CustomerOrderResponse order, OrderStatus... statuses) {
        for (OrderStatus status : statuses) {
            customerOrderService.updateOrderStatus(order.getId(), status);
        }
    }

    private void cancel(CustomerOrderResponse order) {
        customerOrderService.cancelOrder(order.getId(), customer.user().getId(), RoleName.CUSTOMER);
    }

    /** Waits until this many emails went out in all, checks that no more follow, and returns them in order. */
    private List<SimpleMailMessage> sent(int count) {
        ArgumentCaptor<SimpleMailMessage> messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000).atLeast(count)).send(any(SimpleMailMessage.class));
        verify(mailSender, after(400).times(count)).send(messages.capture());
        return messages.getAllValues();
    }

    private static void assertContains(SimpleMailMessage message, String... parts) {
        for (String part : parts) {
            assertTrue(message.getText().contains(part), () -> "no \"" + part + "\" in: " + message.getText());
        }
    }

    @Test
    void confirmedAndReadyAreEmailedAndTheOtherStepsAreNot() {
        CustomerOrderResponse order = paidOrder();
        moveTo(order, OrderStatus.CONFIRMED);

        SimpleMailMessage confirmed = sent(1).getFirst();
        assertArrayEquals(new String[]{customer.user().getEmail()}, confirmed.getTo());
        assertTrue(confirmed.getSubject().endsWith(" - Order #" + order.getId() + " is confirmed"));
        assertContains(confirmed, "Hi " + customer.user().getUsername(), "2 x " + product.getName() + " - ₹200.00", "Total: ₹200.00");

        moveTo(order, OrderStatus.PROCESSING, OrderStatus.READY, OrderStatus.DELIVERED);

        SimpleMailMessage ready = sent(2).getLast();
        assertTrue(ready.getSubject().endsWith("Order #" + order.getId() + " is ready"));
        assertContains(ready, "1 Test Street\nBengaluru, Karnataka 560001");
    }

    @Test
    void aCancelledOrderGetsOneEmailThatIncludesTheRefund() {
        CustomerOrderResponse order = paidOrder();
        cancel(order);
        // Razorpay also reports the refund it has just made.
        paymentService.processWebhookRefundProcessed("pay_" + order.getId());

        SimpleMailMessage cancelled = sent(1).getFirst();
        assertTrue(cancelled.getSubject().endsWith("Order #" + order.getId() + " is cancelled"));
        assertContains(cancelled, "has been cancelled", "We've refunded ₹200.00 in full");
    }

    @Test
    void aRefundThatIsDelayedIsEmailedWhenItGoesThrough() {
        when(paymentGateway.initiateRefund(any(), any(), any(), any(), any()))
                .thenReturn(new PaymentGatewayRefund(null, "failed", false));
        CustomerOrderResponse order = paidOrder();
        cancel(order);
        assertContains(sent(1).getFirst(), "Your full refund of ₹200.00 is being processed");

        paymentService.processWebhookRefundProcessed("pay_" + order.getId());
        paymentService.processWebhookRefundProcessed("pay_" + order.getId());

        SimpleMailMessage refunded = sent(2).getLast();
        assertTrue(refunded.getSubject().endsWith("Refund for order #" + order.getId()));
        assertContains(refunded, "Your refund of ₹200.00", "has been issued");
    }

    @Test
    void aPaymentThatCameTooLateIsExplained() {
        CustomerOrderResponse late = fixtures.order(customer, product, 10);
        CustomerOrder expired = customerOrderRepository.findById(late.getId()).orElseThrow();
        expired.setExpiresAt(Instant.now().minusSeconds(60));
        customerOrderRepository.save(expired);
        fixtures.order(customer, product, 10);

        assertThrows(PaymentRefundRequiredException.class, () -> fixtures.pay(customer, late));

        assertContains(sent(1).getFirst(), "could no longer be fulfilled", "We've refunded ₹1000.00 in full");
    }

    @Test
    void nothingIsSentForAnUnpaidOrARejectedOrARolledBackChange() {
        CustomerOrderResponse unpaid = fixtures.order(customer, product, 1);
        cancel(unpaid);

        CustomerOrderResponse order = paidOrder();
        assertThrows(BusinessRuleException.class, () -> moveTo(order, OrderStatus.READY));
        transactionTemplate.executeWithoutResult(transaction -> {
            moveTo(order, OrderStatus.CONFIRMED);
            transaction.setRollbackOnly();
        });

        sent(0);
    }

    @Test
    void anAccountWithoutAnAddressIsSkipped() {
        CustomerOrderResponse order = paidOrder();
        UserAccount user = userAccountRepository.findById(customer.user().getId()).orElseThrow();
        user.setEmail(null);
        userAccountRepository.save(user);

        moveTo(order, OrderStatus.CONFIRMED);

        sent(0);
    }

    @Test
    void aBrokenOrSlowMailServerNeitherStopsNorDelaysTheOrder() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(call -> {
            release.await(10, TimeUnit.SECONDS);
            throw new MailSendException("mail server is down");
        }).when(mailSender).send(any(SimpleMailMessage.class));

        CustomerOrderResponse order = paidOrder();
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> cancel(order));
        release.countDown();

        sent(1);
        assertEquals(OrderStatus.CANCELLED, customerOrderRepository.findById(order.getId()).orElseThrow().getOrderStatus());
        assertEquals(PaymentStatus.REFUNDED, paymentRepository.findByOrderId(order.getId()).orElseThrow().getPaymentStatus());
    }
}
