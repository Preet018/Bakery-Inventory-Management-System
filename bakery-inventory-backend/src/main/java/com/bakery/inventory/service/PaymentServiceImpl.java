package com.bakery.inventory.service;

import com.bakery.inventory.dto.payment.*;
import com.bakery.inventory.dto.payment.PaymentVerificationRequest;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.PaymentRefundRequiredException;
import com.bakery.inventory.exception.ResourceNotFoundException;
import com.bakery.inventory.repository.CustomerOrderRepository;
import com.bakery.inventory.repository.PaymentRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private static final String PAYMENT_PROVIDER = "RAZORPAY";
    private static final String PAYMENT_CURRENCY = "INR";

    private final InventoryService inventoryService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final PaymentGateway paymentGateway;
    private final PaymentRepository paymentRepository;
    private final CustomerOrderRepository customerOrderRepository;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public PaymentResponse createPayment(Integer orderId, PaymentMethod paymentMethod, BigDecimal amount) {
        CustomerOrder order = customerOrderRepository.findById(orderId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Order not found with id: " + orderId
                                )
                        );

        Payment payment = new Payment();

        payment.setOrder(order);
        payment.setPaymentMethod(paymentMethod);
        payment.setPaymentStatus(PaymentStatus.PENDING);
        payment.setProvider(PAYMENT_PROVIDER);
        payment.setAmount(amount);
        payment.setCurrency(PAYMENT_CURRENCY);

        Instant now = clock.instant();

        payment.setCreatedAt(now);
        payment.setUpdatedAt(now);

        PaymentGatewayOrder gatewayOrder = paymentGateway.createOrder(orderId, amount, PAYMENT_CURRENCY);

        payment.setProviderOrderId(gatewayOrder.getProviderOrderId());

        Payment savedPayment = paymentRepository.save(payment);

        return mapToResponse(
                savedPayment,
                gatewayOrder.getProviderKeyId()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentByOrderId(Integer orderId, Integer requestingUserId, RoleName requestingRole) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Payment not found for order id: " + orderId
                                )
                        );

        assertCanAccess(payment, requestingUserId, requestingRole);

        return mapToResponse(payment, null);
    }

    @Override
    @Transactional(noRollbackFor = PaymentRefundRequiredException.class)
    public PaymentResponse verifyAndConfirmPayment(Integer paymentId, PaymentVerificationRequest request, Integer requestingUserId, RoleName requestingRole) {
        Payment payment = findForUpdate(paymentId);

        assertCanAccess(payment, requestingUserId, requestingRole);

        if (payment.getPaymentStatus() == PaymentStatus.PAID) {
            return mapToResponse(payment, null);
        }

        if (!payment.getProviderOrderId().equals(request.getRazorpayOrderId())) {
            throw new BadRequestException(
                    "Razorpay order does not match payment"
            );
        }

        PaymentGatewayVerification verification = paymentGateway
                .verifyPayment(
                        payment.getProviderOrderId(),
                        request.getRazorpayPaymentId(),
                        request.getRazorpaySignature(),
                        payment.getAmount(),
                        payment.getCurrency()
                );

        if (!verification.isVerified()) {
            throw new BadRequestException(
                    "Razorpay payment verification failed"
            );
        }

        payment.setProviderSignature(request.getRazorpaySignature());

        return confirmPayment(payment, request.getRazorpayPaymentId());
    }

    @Override
    @Transactional
    public PaymentResponse markAsFailed(Integer paymentId, Integer requestingUserId, RoleName requestingRole) {
        Payment payment = findForUpdate(paymentId);

        assertCanAccess(payment, requestingUserId, requestingRole);

        if (payment.getPaymentStatus() == PaymentStatus.FAILED) {
            return mapToResponse(payment, null);
        }

        if (payment.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new BusinessRuleException(
                    "Paid payment cannot be marked as failed"
            );
        }

        CustomerOrder order = payment.getOrder();

        // Cancelling the unpaid order is what ends its stock hold.
        if (order.getOrderStatus() == OrderStatus.PENDING_PAYMENT) {
            order.setOrderStatus(OrderStatus.CANCELLED);
            order.setUpdatedAt(clock.instant());

            customerOrderRepository.save(order);
        } else if (order.getOrderStatus() != OrderStatus.CANCELLED) {
            throw new BusinessRuleException(
                    "Payment cannot be marked as failed for order status: " + order.getOrderStatus()
            );
        }

        payment.setPaymentStatus(PaymentStatus.FAILED);
        payment.setUpdatedAt(clock.instant());

        return mapToResponse(paymentRepository.save(payment), null);
    }

    @Override
    @Transactional(noRollbackFor = PaymentRefundRequiredException.class)
    public void processWebhookPaymentCaptured(String razorpayOrderId, String razorpayPaymentId) {
        Integer paymentId = paymentRepository.findIdByProviderOrderId(razorpayOrderId).orElse(null);

        if (paymentId == null) {
            log.warn("Razorpay capture for unknown order {}", razorpayOrderId);
            return;
        }

        confirmPayment(findForUpdate(paymentId), razorpayPaymentId);
    }

    @Override
    @Transactional
    public void processWebhookRefundProcessed(String razorpayPaymentId) {
        paymentRepository.findIdByProviderPaymentId(razorpayPaymentId).map(this::findForUpdate).ifPresent(payment -> {
            // Usually refundPayment has recorded it already, and the customer knows.
            if (payment.getPaymentStatus() == PaymentStatus.REFUNDED) {
                return;
            }

            payment.setPaymentStatus(PaymentStatus.REFUNDED);
            payment.setUpdatedAt(clock.instant());
            paymentRepository.save(payment);

            eventPublisher.publishEvent(new OrderEmail(payment.getOrder().getId(), OrderEmail.Type.REFUNDED));
        });
    }

    private Payment findForUpdate(Integer paymentId) {
        return paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Payment not found with id: " + paymentId
                        )
                );
    }

    // Customers may only touch payments of their own orders; ADMIN may access any.
    private void assertCanAccess(Payment payment, Integer requestingUserId, RoleName requestingRole) {
        if (requestingRole != RoleName.ADMIN && !payment.getOrder().getUser().getId().equals(requestingUserId)) {
            throw new AccessDeniedException(
                    "You are not authorized to access this payment."
            );
        }
    }

    /** Runs in its own transaction because it is called after the cancelling transaction has committed. */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PaymentResponse refundPayment(Integer orderId) {
        Payment payment = paymentRepository.findByOrderIdForUpdate(orderId)
                .orElse(null);

        if (payment == null) {
            return null;
        }

        boolean refundable = payment.getPaymentStatus() == PaymentStatus.PAID
                || payment.getPaymentStatus() == PaymentStatus.REQUIRES_REFUND;

        if (!refundable || payment.getProviderPaymentId() == null) {
            return mapToResponse(payment, null);
        }

        // Deterministic receipt and idempotency key, so a retried refund never pays out twice.
        String receipt = "REFUND_ORDER_" + orderId;
        String idempotencyKey = "ORDER_" + orderId + "_PAYMENT_" + payment.getProviderPaymentId() + "_REFUND";
        PaymentGatewayRefund refundResult = paymentGateway.initiateRefund(
                payment.getProviderPaymentId(),
                payment.getAmount(),
                payment.getCurrency() != null ? payment.getCurrency() : PAYMENT_CURRENCY,
                receipt,
                idempotencyKey
        );

        if (!refundResult.isSuccessful()) {
            throw new BusinessRuleException(
                    "Razorpay refund could not be completed for order #" + orderId + ". Status: " + refundResult.getStatus()
            );
        }

        payment.setPaymentStatus(PaymentStatus.REFUNDED);
        payment.setUpdatedAt(clock.instant());

        return mapToResponse(paymentRepository.save(payment), null);
    }

    /**
     * Razorpay has captured the money. The customer gets either the order or a refund: if the order was
     * cancelled, or its hold expired and an item sold out meanwhile, the refund state is saved and the
     * refund itself runs after commit.
     */
    private PaymentResponse confirmPayment(Payment payment, String providerPaymentId) {
        PaymentStatus status = payment.getPaymentStatus();

        // The browser and the webhook both report the same capture; whichever arrives second is a no-op.
        if (status == PaymentStatus.PAID || status == PaymentStatus.REQUIRES_REFUND || status == PaymentStatus.REFUNDED) {
            return mapToResponse(payment, null);
        }

        // Waits for a cancellation in progress and then reads the order as it left it.
        CustomerOrder order = payment.getOrder();
        entityManager.refresh(order, LockModeType.PESSIMISTIC_WRITE);

        Instant now = clock.instant();

        payment.setProviderPaymentId(providerPaymentId);
        payment.setUpdatedAt(now);
        order.setUpdatedAt(now);

        if (order.getOrderStatus() == OrderStatus.PENDING_PAYMENT && inventoryService.sellOrderStock(order)) {
            payment.setPaymentStatus(PaymentStatus.PAID);
            order.setOrderStatus(OrderStatus.PLACED);

            paymentRepository.save(payment);
            customerOrderRepository.save(order);

            return mapToResponse(payment, null);
        }

        payment.setPaymentStatus(PaymentStatus.REQUIRES_REFUND);
        if (order.getOrderStatus() == OrderStatus.PENDING_PAYMENT) {
            order.setOrderStatus(OrderStatus.CANCELLED);
        }

        paymentRepository.save(payment);
        customerOrderRepository.save(order);

        eventPublisher.publishEvent(new RefundRequestedEvent(order.getId(), OrderEmail.Type.PAID_TOO_LATE));

        throw new PaymentRefundRequiredException(
                "Your payment was received, but order #" + order.getId()
                        + " can no longer be fulfilled because it was cancelled or an item sold out. A full refund has been started."
        );
    }

    private PaymentResponse mapToResponse(Payment payment, String providerKeyId) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrder().getId(),
                payment.getPaymentMethod(),
                payment.getPaymentStatus(),
                payment.getProvider(),
                payment.getProviderOrderId(),
                payment.getProviderPaymentId(),
                providerKeyId,
                payment.getAmount(),
                payment.getCurrency(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}