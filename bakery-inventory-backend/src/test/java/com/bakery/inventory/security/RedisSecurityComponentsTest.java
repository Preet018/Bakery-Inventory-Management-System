package com.bakery.inventory.security;

import com.bakery.inventory.RedisTestSupport;
import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.TooManyRequestsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RedisSecurityComponentsTest {

    private StringRedisTemplate redis;
    private AdminDeletionSecurityManager deletionManager;
    private RateLimiter rateLimiter;
    private TokenStore tokenStore;
    private final MutableClock clock = new MutableClock();

    @BeforeEach
    void setUp() {
        redis = RedisTestSupport.cleanTemplate();
        deletionManager = new AdminDeletionSecurityManager(redis);
        rateLimiter = new RateLimiter(redis);
        tokenStore = new TokenStore(redis, clock);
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

    @Test
    void refreshToken_shouldWorkOnceAndOnlyAsAHash() {
        String token = tokenStore.issueRefreshToken(7);

        assertTrue(redis.keys("auth:refresh:*").stream().noneMatch(key -> key.contains(token)));
        assertEquals(Optional.of(7), tokenStore.consumeRefreshToken(token));
        assertEquals(Optional.empty(), tokenStore.consumeRefreshToken(token));
        assertEquals(Optional.empty(), tokenStore.consumeRefreshToken("made-up"));
    }

    @Test
    void revokingAllSessions_shouldEndTokensIssuedBeforeButNotAfter() {
        Instant issuedEarlier = clock.instant();
        String earlierRefresh = tokenStore.issueRefreshToken(7);

        clock.advanceSeconds(10);
        tokenStore.revokeAllSessions(7);

        assertTrue(tokenStore.isAccessTokenRevoked("jti-old", 7, issuedEarlier));
        assertEquals(Optional.empty(), tokenStore.consumeRefreshToken(earlierRefresh));

        clock.advanceSeconds(1);
        String laterRefresh = tokenStore.issueRefreshToken(7);
        assertFalse(tokenStore.isAccessTokenRevoked("jti-new", 7, clock.instant()));
        assertEquals(Optional.of(7), tokenStore.consumeRefreshToken(laterRefresh));

        assertFalse(tokenStore.isAccessTokenRevoked("jti-other-user", 8, issuedEarlier));
    }

    @Test
    void revokedAccessToken_shouldBeRememberedUntilItWouldExpire() {
        tokenStore.revokeAccessToken("jti-1", clock.instant().plusSeconds(600));
        tokenStore.revokeAccessToken("jti-expired", clock.instant().minusSeconds(1));

        assertTrue(tokenStore.isAccessTokenRevoked("jti-1", 7, clock.instant()));
        assertFalse(tokenStore.isAccessTokenRevoked("jti-expired", 7, clock.instant()));

        Long ttl = redis.getExpire("auth:revoked:jti-1");
        assertTrue(ttl > 590 && ttl <= 600);
    }

    /** A clock the test can move forward. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advanceSeconds(long seconds) {
            now = now.plusSeconds(seconds);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
