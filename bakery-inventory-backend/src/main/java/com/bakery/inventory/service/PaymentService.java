package com.bakery.inventory.service;

import com.bakery.inventory.dto.payment.PaymentResponse;
import com.bakery.inventory.dto.payment.PaymentVerificationRequest;
import com.bakery.inventory.entity.PaymentMethod;

import com.bakery.inventory.entity.RoleName;

public interface PaymentService {
    PaymentResponse createPayment(Integer orderId, PaymentMethod paymentMethod, java.math.BigDecimal amount);

    PaymentResponse getPaymentByOrderId(Integer orderId, Integer requestingUserId, RoleName requestingRole);

    PaymentResponse verifyAndConfirmPayment(Integer paymentId, PaymentVerificationRequest request, Integer requestingUserId, RoleName requestingRole);

    PaymentResponse markAsFailed(Integer paymentId, Integer requestingUserId, RoleName requestingRole);

    void processWebhookPaymentCaptured(String razorpayOrderId, String razorpayPaymentId);

    void processWebhookRefundProcessed(String razorpayPaymentId);

    PaymentResponse refundPayment(Integer orderId);
}