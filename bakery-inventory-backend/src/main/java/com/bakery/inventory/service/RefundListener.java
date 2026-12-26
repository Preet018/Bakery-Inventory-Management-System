package com.bakery.inventory.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Calls Razorpay only once the cancellation (or failed fulfilment) is safely saved. If the call fails,
 * the payment stays REQUIRES_REFUND, which is visible to admins and safe to retry.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefundListener {

    private final PaymentService paymentService;
    private final OrderEmailSender orderEmailSender;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRefundRequested(RefundRequestedEvent event) {
        try {
            paymentService.refundPayment(event.orderId());
        } catch (RuntimeException exception) {
            log.error("Refund for order {} failed; payment stays REQUIRES_REFUND: {}", event.orderId(), exception.getMessage());
        }

        // After the attempt, so one email can say both that the order is cancelled and how the refund went.
        orderEmailSender.send(new OrderEmail(event.orderId(), event.reason()));
    }
}
