package com.bakery.inventory.service;

import com.bakery.inventory.entity.CustomerOrder;
import com.bakery.inventory.entity.OrderItem;
import com.bakery.inventory.entity.PaymentStatus;
import com.bakery.inventory.repository.CustomerOrderRepository;
import com.bakery.inventory.repository.OrderItemRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Tells customers how their order is doing. Runs after the change is saved and on another thread, so a slow or
 * broken mail server can't delay or undo an order; a message that can't be sent is logged and dropped.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEmailSender {

    private final CustomerOrderRepository customerOrderRepository;
    private final OrderItemRepository orderItemRepository;
    private final JavaMailSender mailSender;

    @Value("${app.brand-name}")
    private String brandName;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(OrderEmail email) {
        try {
            CustomerOrder order = customerOrderRepository.findWithUserAndPaymentById(email.orderId()).orElseThrow();
            String recipient = order.getUser().getEmail();

            // A deleted account keeps its orders but not its address.
            if (recipient == null) {
                return;
            }

            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(recipient);
            message.setSubject(brandName + " - " + subject(email));
            message.setText("Hi " + order.getUser().getUsername() + ",\n\n" + body(email.type(), order) + "\n\n" + brandName);

            mailSender.send(message);
            log.info("Sent {} email for order {} to {}", email.type(), email.orderId(), EmailMask.mask(recipient));
        } catch (Exception e) {
            log.error("Failed to send {} email for order {}: {}", email.type(), email.orderId(), e.getMessage(), e);
        }
    }

    private static String subject(OrderEmail email) {
        String order = "Order #" + email.orderId();

        return switch (email.type()) {
            case CONFIRMED -> order + " is confirmed";
            case READY -> order + " is ready";
            case CANCELLED, PAID_TOO_LATE -> order + " is cancelled";
            case REFUNDED -> "Refund for order #" + email.orderId();
        };
    }

    private String body(OrderEmail.Type type, CustomerOrder order) {
        String number = "order #" + order.getId();

        return switch (type) {
            case CONFIRMED -> "We've confirmed your " + number + " and will start preparing it soon. "
                    + "We'll email you again when it's ready.\n\n" + items(order);
            case READY -> "Your " + number + " is ready and will be delivered to:\n\n" + address(order) + "\n\n" + items(order);
            case CANCELLED -> "Your " + number + " has been cancelled. " + refund(order) + "\n\n" + items(order);
            case PAID_TOO_LATE -> "We received your payment for " + number + ", but the order could no longer be fulfilled "
                    + "because it was cancelled or an item sold out. " + refund(order) + "\n\n" + items(order);
            case REFUNDED -> "Your refund of " + money(order.getPayment().getAmount()) + " for " + number + " has been issued. "
                    + "Your bank may take a few days to show it.";
        };
    }

    private static String refund(CustomerOrder order) {
        String amount = money(order.getPayment().getAmount());

        return order.getPayment().getPaymentStatus() == PaymentStatus.REFUNDED
                ? "We've refunded " + amount + " in full. Your bank may take a few days to show it."
                : "Your full refund of " + amount + " is being processed. We'll email you when it has been issued.";
    }

    private String items(CustomerOrder order) {
        List<OrderItem> items = orderItemRepository.findWithProductByOrderIdIn(List.of(order.getId()));

        return items.stream()
                .map(item -> item.getQuantity() + " x " + item.getProduct().getName() + " - " + money(item.getSubtotal()))
                .collect(Collectors.joining("\n"))
                + "\nTotal: " + money(order.getTotalAmount());
    }

    private static String address(CustomerOrder order) {
        String landmark = order.getDeliveryLandmark();

        return order.getDeliveryAddress()
                + (landmark == null || landmark.isBlank() ? "" : "\n" + landmark)
                + "\n" + order.getDeliveryCity() + ", " + order.getDeliveryState() + " " + order.getDeliveryPostalCode();
    }

    private static String money(BigDecimal amount) {
        return "₹" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
