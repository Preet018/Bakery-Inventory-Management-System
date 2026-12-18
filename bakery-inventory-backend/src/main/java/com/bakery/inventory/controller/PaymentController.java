package com.bakery.inventory.controller;

import com.bakery.inventory.security.Access;
import com.bakery.inventory.dto.payment.PaymentResponse;
import com.bakery.inventory.dto.payment.PaymentVerificationRequest;
import com.bakery.inventory.security.CustomUserDetails;
import com.bakery.inventory.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Access.CustomerOrAdmin
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Validated
public class PaymentController {
    private final PaymentService paymentService;

    @GetMapping("/order/{orderId}")
    public ResponseEntity<PaymentResponse> getPaymentByOrderId(Authentication authentication, @Positive(message = "Order ID must be positive") @PathVariable Integer orderId) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        return ResponseEntity.ok(
                paymentService.getPaymentByOrderId(orderId, userDetails.getUserId(), userDetails.getRole())
        );
    }

    @PostMapping("/{paymentId}/verify")
    public ResponseEntity<PaymentResponse> verifyAndConfirmPayment(Authentication authentication, @Positive(message = "Payment ID must be positive") @PathVariable Integer paymentId, @Valid @RequestBody PaymentVerificationRequest request) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        return ResponseEntity.ok(
                paymentService.verifyAndConfirmPayment(
                        paymentId,
                        request,
                        userDetails.getUserId(),
                        userDetails.getRole()
                )
        );
    }

    @PostMapping("/{paymentId}/fail")
    public ResponseEntity<PaymentResponse> markAsFailed(Authentication authentication, @Positive(message = "Payment ID must be positive") @PathVariable Integer paymentId) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        return ResponseEntity.ok(
                paymentService.markAsFailed(paymentId, userDetails.getUserId(), userDetails.getRole())
        );
    }
}
