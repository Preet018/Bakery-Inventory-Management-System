package com.bakery.inventory.service;

import com.bakery.inventory.dto.payment.PaymentResponse;
import com.bakery.inventory.dto.payment.PaymentVerificationRequest;
import com.bakery.inventory.entity.PaymentMethod;

public interface PaymentService {
    PaymentResponse createPayment(Integer orderId, PaymentMethod paymentMethod, java.math.BigDecimal amount);

    PaymentResponse getPaymentByOrderId(Integer orderId, Integer requestingUserId, String requestingRole);

    PaymentResponse verifyAndConfirmPayment(Integer paymentId, PaymentVerificationRequest request, Integer requestingUserId, String requestingRole);

    PaymentResponse markAsFailed(Integer paymentId, Integer requestingUserId, String requestingRole);

    void processWebhookPaymentCaptured(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature);

    void processWebhookPaymentFailed(String razorpayOrderId, String razorpayPaymentId);

    PaymentResponse refundPayment(Integer orderId);
}