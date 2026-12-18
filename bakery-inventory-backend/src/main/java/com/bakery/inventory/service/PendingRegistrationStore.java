package com.bakery.inventory.service;

import com.bakery.inventory.dto.auth.PendingRegistration;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pending signups and their username reservations live in Redis and expire on their own.
 * The username key maps a lowercased username to the email that holds it.
 */
@Component
@RequiredArgsConstructor
public class PendingRegistrationStore {

    static final Duration TTL = Duration.ofMinutes(30);

    // KEYS: pending hash, username key. ARGV: username, email, passwordHash, ttl seconds.
    private static final RedisScript<Long> SAVE = RedisScript.of("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'username', ARGV[1], 'email', ARGV[2], 'passwordHash', ARGV[3])
            redis.call('EXPIRE', KEYS[1], ARGV[4])
            redis.call('SET', KEYS[2], ARGV[2], 'EX', ARGV[4])
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    /** Claims the username for this email; true if it is free or already held by the same email. */
    public boolean reserveUsername(String username, String email) {
        String key = usernameKey(username);

        if (Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, email, TTL))) {
            return true;
        }

        return email.equals(redisTemplate.opsForValue().get(key));
    }

    public void releaseUsername(String username) {
        redisTemplate.delete(usernameKey(username));
    }

    /** Saves (or replaces) the signup and restarts the TTL of both keys. */
    public void save(PendingRegistration pending) {
        redisTemplate.execute(
                SAVE,
                List.of(pendingKey(pending.email()), usernameKey(pending.username())),
                pending.username(),
                pending.email(),
                pending.passwordHash(),
                String.valueOf(TTL.toSeconds())
        );
    }

    public Optional<PendingRegistration> findByEmail(String email) {
        Map<Object, Object> fields = redisTemplate.opsForHash().entries(pendingKey(email));

        if (fields.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(new PendingRegistration(
                (String) fields.get("username"),
                (String) fields.get("email"),
                (String) fields.get("passwordHash")
        ));
    }

    public void remove(PendingRegistration pending) {
        redisTemplate.delete(List.of(pendingKey(pending.email()), usernameKey(pending.username())));
    }

    private static String pendingKey(String email) {
        return "signup:pending:" + email;
    }

    private static String usernameKey(String username) {
        return "signup:username:" + username.trim().toLowerCase();
    }
}
