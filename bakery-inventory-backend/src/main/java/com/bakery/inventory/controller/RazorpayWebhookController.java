package com.bakery.inventory.controller;

import com.bakery.inventory.exception.PaymentRefundRequiredException;
import com.bakery.inventory.service.PaymentService;
import com.razorpay.Utils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
@Slf4j
public class RazorpayWebhookController {

    // Razorpay retries failed deliveries for up to 24 hours.
    private static final Duration EVENT_DEDUPE_TTL = Duration.ofHours(25);

    private final PaymentService paymentService;
    private final StringRedisTemplate redisTemplate;

    @Value("${razorpay.webhook.secret}")
    private String webhookSecret;

    @PostMapping("/razorpay")
    public ResponseEntity<String> handleRazorpayWebhook(
            @RequestBody String requestBody,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId
    ) {
        if (!isSignatureValid(requestBody, signature)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid signature");
        }

        String dedupeKey = eventId != null && !eventId.isBlank() ? "webhook:razorpay:" + eventId : null;

        if (dedupeKey != null && !Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(dedupeKey, "1", EVENT_DEDUPE_TTL))) {
            return ResponseEntity.ok("Duplicate event ignored");
        }

        try {
            handleEvent(new JSONObject(requestBody));
            return ResponseEntity.ok("OK");
        } catch (PaymentRefundRequiredException handled) {
            log.info("Razorpay capture led to a refund: {}", handled.getMessage());
            return ResponseEntity.ok("Refund started");
        } catch (Exception exception) {
            // Forget the event and answer non-2xx so Razorpay delivers it again.
            if (dedupeKey != null) {
                redisTemplate.delete(dedupeKey);
            }
            log.error("Error processing Razorpay webhook: {}", exception.getMessage(), exception);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Processing failed");
        }
    }

    private boolean isSignatureValid(String requestBody, String signature) {
        if (signature == null || signature.isBlank() || webhookSecret == null || webhookSecret.isBlank()) {
            log.warn("Rejected Razorpay webhook without a signature or without a configured secret");
            return false;
        }

        try {
            return Utils.verifyWebhookSignature(requestBody, signature, webhookSecret);
        } catch (Exception exception) {
            log.warn("Could not verify Razorpay webhook signature: {}", exception.getMessage());
            return false;
        }
    }

    private void handleEvent(JSONObject json) {
        String event = json.optString("event");
        JSONObject payload = json.optJSONObject("payload");

        log.info("Received Razorpay webhook event: {}", event);

        switch (event) {
            case "payment.captured", "order.paid" -> {
                JSONObject payment = entity(payload, "payment");
                paymentService.processWebhookPaymentCaptured(payment.getString("order_id"), payment.getString("id"));
            }
            case "refund.processed" -> paymentService.processWebhookRefundProcessed(entity(payload, "refund").getString("payment_id"));
            // A failed attempt is not final: the customer can retry in the same checkout, and an
            // unpaid order simply stops holding stock when it expires.
            case "payment.failed" -> log.info("Razorpay payment attempt failed; order stays open for a retry");
            default -> log.debug("Ignoring Razorpay event {}", event);
        }
    }

    private static JSONObject entity(JSONObject payload, String name) {
        return payload.getJSONObject(name).getJSONObject("entity");
    }
}
