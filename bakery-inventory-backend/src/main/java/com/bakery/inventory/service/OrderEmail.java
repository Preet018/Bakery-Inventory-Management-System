package com.bakery.inventory.service;

/** Publish this to email an order's customer; {@link OrderEmailSender} sends it once the transaction has committed. */
public record OrderEmail(Integer orderId, Type type) {

    public enum Type {
        CONFIRMED,
        READY,
        /** A paid order was cancelled. Also says how its refund stands. */
        CANCELLED,
        /** The money arrived when the order could no longer be fulfilled. Also says how its refund stands. */
        PAID_TOO_LATE,
        /** A refund that was still open when the cancellation was emailed has gone through. */
        REFUNDED
    }
}
