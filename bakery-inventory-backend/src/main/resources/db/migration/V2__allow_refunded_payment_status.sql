-- PaymentStatus.REFUNDED is set after a successful Razorpay refund but was missing from the check,
-- so the refund went through at Razorpay while the DB commit failed.
ALTER TABLE payment DROP CHECK chk_payment_status;

ALTER TABLE payment
    ADD CONSTRAINT chk_payment_status
        CHECK (
            payment_status IN (
                'PENDING',
                'PAID',
                'FAILED',
                'REQUIRES_REFUND',
                'REFUNDED'
            )
        );
