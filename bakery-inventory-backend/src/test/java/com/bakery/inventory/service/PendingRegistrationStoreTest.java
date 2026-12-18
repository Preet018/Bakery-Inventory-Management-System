package com.bakery.inventory.service;

import com.bakery.inventory.RedisTestSupport;
import com.bakery.inventory.dto.auth.PendingRegistration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PendingRegistrationStoreTest {

    private StringRedisTemplate redis;
    private PendingRegistrationStore store;

    @BeforeEach
    void setUp() {
        redis = RedisTestSupport.cleanTemplate();
        store = new PendingRegistrationStore(redis);
    }

    @Test
    void save_shouldStoreSignupAndReserveUsernameWithExpiry() {
        PendingRegistration pending = new PendingRegistration("Baker", "baker@example.com", "hash");

        store.save(pending);

        assertEquals(Optional.of(pending), store.findByEmail("baker@example.com"));
        assertTrue(redis.getExpire("signup:pending:baker@example.com") > 0);
        assertEquals("baker@example.com", redis.opsForValue().get("signup:username:baker"));
        assertTrue(redis.getExpire("signup:username:baker") > 0);
    }

    @Test
    void reserveUsername_shouldBeCaseInsensitiveAndOwnedByOneEmail() {
        assertTrue(store.reserveUsername("Baker", "first@example.com"));
        assertTrue(store.reserveUsername("baker", "first@example.com"));
        assertFalse(store.reserveUsername("BAKER", "second@example.com"));

        store.releaseUsername("baker");

        assertTrue(store.reserveUsername("baker", "second@example.com"));
    }

    @Test
    void remove_shouldDeleteSignupAndUsernameReservation() {
        PendingRegistration pending = new PendingRegistration("baker", "baker@example.com", "hash");
        store.save(pending);

        store.remove(pending);

        assertTrue(store.findByEmail("baker@example.com").isEmpty());
        assertTrue(store.reserveUsername("baker", "someone@example.com"));
    }
}
