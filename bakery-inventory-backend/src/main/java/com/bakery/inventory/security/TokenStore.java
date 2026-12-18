package com.bakery.inventory.security;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Session state the stateless JWTs can't carry, kept in Redis:
 * single-use refresh tokens, signed-out access tokens, and a per-user "valid after" time
 * that ends every session at once (password change, account deletion, deactivation).
 */
@Component
@RequiredArgsConstructor
public class TokenStore {

    public static final Duration REFRESH_TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;
    private final Clock clock;

    private final SecureRandom secureRandom = new SecureRandom();

    public String issueRefreshToken(Integer userId) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        redisTemplate.opsForValue().set(refreshKey(token), userId + ":" + clock.instant().getEpochSecond(), REFRESH_TTL);

        return token;
    }

    /** Reading a refresh token deletes it, so each one works once. Empty if unknown, expired or revoked. */
    public Optional<Integer> consumeRefreshToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }

        String value = redisTemplate.opsForValue().getAndDelete(refreshKey(token));

        if (value == null) {
            return Optional.empty();
        }

        String[] parts = value.split(":");
        Integer userId = Integer.valueOf(parts[0]);

        return issuedBeforeRevocation(userId, Long.parseLong(parts[1])) ? Optional.empty() : Optional.of(userId);
    }

    public void revokeRefreshToken(String token) {
        if (token != null && !token.isBlank()) {
            redisTemplate.delete(refreshKey(token));
        }
    }

    /** Remembered only until the token would have expired anyway. */
    public void revokeAccessToken(String tokenId, Instant expiresAt) {
        Duration remaining = Duration.between(clock.instant(), expiresAt);

        if (!remaining.isNegative() && !remaining.isZero()) {
            redisTemplate.opsForValue().set(revokedKey(tokenId), "1", remaining);
        }
    }

    /** Every token issued to this user up to now stops working. */
    public void revokeAllSessions(Integer userId) {
        redisTemplate.opsForValue().set(validAfterKey(userId), String.valueOf(clock.instant().getEpochSecond()), REFRESH_TTL.plusDays(1));
    }

    public boolean isAccessTokenRevoked(String tokenId, Integer userId, Instant issuedAt) {
        List<String> values = redisTemplate.opsForValue().multiGet(List.of(revokedKey(tokenId), validAfterKey(userId)));

        return values.get(0) != null
                || (values.get(1) != null && issuedAt.getEpochSecond() < Long.parseLong(values.get(1)));
    }

    private boolean issuedBeforeRevocation(Integer userId, long issuedAtEpochSecond) {
        String validAfter = redisTemplate.opsForValue().get(validAfterKey(userId));

        return validAfter != null && issuedAtEpochSecond < Long.parseLong(validAfter);
    }

    // Only a hash is stored, so a copy of Redis doesn't hand out working refresh tokens.
    private static String refreshKey(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return "auth:refresh:" + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String revokedKey(String tokenId) {
        return "auth:revoked:" + tokenId;
    }

    private static String validAfterKey(Integer userId) {
        return "auth:valid-after:" + userId;
    }
}
