package com.bakery.inventory.security;

import com.bakery.inventory.RedisTestSupport;
import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.TooManyRequestsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class RedisSecurityComponentsTest {

    private StringRedisTemplate redis;
    private AdminDeletionSecurityManager deletionManager;
    private RateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        redis = RedisTestSupport.cleanTemplate();
        deletionManager = new AdminDeletionSecurityManager(redis);
        rateLimiter = new RateLimiter(redis);
    }

    @Test
    void deletionToken_shouldBeSingleUse() {
        String token = deletionManager.createFinalAuthSession(10, 1, 5);

        assertDoesNotThrow(() -> deletionManager.consumeFinalAuthSession(10, 1, token));
        assertThrows(BadRequestException.class, () -> deletionManager.consumeFinalAuthSession(10, 1, token));
    }

    @Test
    void deletionToken_shouldBeBoundToAdminAndTarget() {
        String token = deletionManager.createFinalAuthSession(10, 1, 5);

        assertThrows(BadRequestException.class, () -> deletionManager.consumeFinalAuthSession(10, 2, token));
        assertTrue(redis.keys("admin-delete:token:*").isEmpty());
    }

    @Test
    void pendingSession_shouldMatchTargetAndExpire() {
        deletionManager.createPendingOtpSession(10, 1, 5);

        assertDoesNotThrow(() -> deletionManager.validatePendingOtpSession(10, 1));
        assertThrows(BadRequestException.class, () -> deletionManager.validatePendingOtpSession(10, 2));
        assertTrue(redis.getExpire("admin-delete:pending:10") > 0);

        deletionManager.removePendingOtpSession(10);

        assertThrows(BadRequestException.class, () -> deletionManager.validatePendingOtpSession(10, 1));
    }

    @Test
    void rateLimiter_shouldBlockAfterLimitWithinWindow() {
        for (int i = 0; i < 3; i++) {
            rateLimiter.check("test", 3, Duration.ofMinutes(1));
        }

        assertThrows(TooManyRequestsException.class, () -> rateLimiter.check("test", 3, Duration.ofMinutes(1)));
        assertTrue(redis.getExpire("ratelimit:test") > 0);
    }
}
