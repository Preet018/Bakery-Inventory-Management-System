package com.bakery.inventory.service;

import com.bakery.inventory.entity.OtpPurpose;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.brand-name}")
    private String brandName;

    // Sent off the request thread so the HTTP response doesn't wait for the SMTP server.
    @Override
    @Async
    public void sendOtpEmail(String recipientEmail, String otp, OtpPurpose purpose) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();

            message.setTo(recipientEmail);
            message.setSubject(brandName + " - " + subject(purpose));
            message.setText(
                    "Your " + brandName + " code " + action(purpose) + " is:\n\n"
                            + "    " + otp + "\n\n"
                            + "It expires in 5 minutes and can be used once.\n\n"
                            + "If you didn't ask for this, you can ignore this email; nothing changes without the code."
            );

            mailSender.send(message);
            log.info("Sent {} code to {}", purpose, EmailMask.mask(recipientEmail));
        } catch (Exception e) {
            log.error("Failed to send {} code to {}: {}", purpose, EmailMask.mask(recipientEmail), e.getMessage(), e);
        }
    }

    private static String subject(OtpPurpose purpose) {
        return switch (purpose) {
            case EMAIL_VERIFICATION -> "Verify your email";
            case PASSWORD_RESET -> "Reset your password";
            case ACCOUNT_DELETION -> "Confirm account deletion";
            case ADMIN_INVENTORY_MANAGER_DELETION -> "Confirm inventory manager removal";
        };
    }

    private static String action(OtpPurpose purpose) {
        return switch (purpose) {
            case EMAIL_VERIFICATION -> "to verify your email address";
            case PASSWORD_RESET -> "to reset your password";
            case ACCOUNT_DELETION -> "to delete your account";
            case ADMIN_INVENTORY_MANAGER_DELETION -> "to permanently remove an inventory manager account";
        };
    }
}
