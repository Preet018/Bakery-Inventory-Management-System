package com.bakery.inventory.exception;

/**
 * The payment was captured but the order can't be fulfilled. The refund state is saved before this is thrown,
 * so methods that throw it are marked to commit instead of rolling back.
 */
public class PaymentRefundRequiredException extends BusinessRuleException {
    public PaymentRefundRequiredException(String message) {
        super(message);
    }
}
