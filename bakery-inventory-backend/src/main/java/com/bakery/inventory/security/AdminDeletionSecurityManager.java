package com.bakery.inventory.security;

import com.bakery.inventory.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * Two-step authorization for an admin permanently deleting an Inventory Manager, kept in Redis:
 * a pending OTP session bound to (admin, target), then a single-use token that expires on its own.
 */
@Component
@RequiredArgsConstructor
public class AdminDeletionSecurityManager {

    private final StringRedisTemplate redisTemplate;

    public void createPendingOtpSession(Integer adminUserId, Integer targetManagerId, int expiryMinutes) {
        redisTemplate.opsForValue().set(
                pendingKey(adminUserId),
                String.valueOf(targetManagerId),
                Duration.ofMinutes(expiryMinutes)
        );
    }

    public void validatePendingOtpSession(Integer adminUserId, Integer targetManagerId) {
        String pendingTarget = redisTemplate.opsForValue().get(pendingKey(adminUserId));

        if (pendingTarget == null) {
            throw new BadRequestException("No active deletion verification session found. Please request a new verification code.");
        }

        if (!pendingTarget.equals(String.valueOf(targetManagerId))) {
            throw new BadRequestException("Verification code was requested for a different manager account. Please request a new verification code for this manager.");
        }
    }

    public void removePendingOtpSession(Integer adminUserId) {
        redisTemplate.delete(pendingKey(adminUserId));
    }

    public String createFinalAuthSession(Integer adminUserId, Integer targetManagerId, int expiryMinutes) {
        String token = UUID.randomUUID().toString();

        redisTemplate.opsForValue().set(
                tokenKey(token),
                adminUserId + ":" + targetManagerId,
                Duration.ofMinutes(expiryMinutes)
        );

        return token;
    }

    /** GETDEL makes the token single-use even under concurrent requests. */
    public void consumeFinalAuthSession(Integer adminUserId, Integer targetManagerId, String token) {
        if (token == null || token.isBlank()) {
            throw new BadRequestException("Verification token is required for permanent deletion.");
        }

        String owner = redisTemplate.opsForValue().getAndDelete(tokenKey(token));

        if (owner == null) {
            throw new BadRequestException("Invalid, expired or already used deletion authorization token. Please verify your identity again.");
        }

        if (!owner.equals(adminUserId + ":" + targetManagerId)) {
            throw new BadRequestException("Deletion authorization token was issued for a different administrator or manager account.");
        }
    }

    private static String pendingKey(Integer adminUserId) {
        return "admin-delete:pending:" + adminUserId;
    }

    private static String tokenKey(String token) {
        return "admin-delete:token:" + token;
    }
}
