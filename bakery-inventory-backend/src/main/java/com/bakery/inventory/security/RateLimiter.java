package com.bakery.inventory.security;

import com.bakery.inventory.exception.TooManyRequestsException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Fixed-window request counter in Redis: at most {@code limit} hits per key per window. */
@Component
@RequiredArgsConstructor
public class RateLimiter {

    private final StringRedisTemplate redisTemplate;

    public void check(String key, int limit, Duration window) {
        String redisKey = "ratelimit:" + key;

        // SET NX EX starts the window with its TTL in one step; INCR keeps that TTL.
        redisTemplate.opsForValue().setIfAbsent(redisKey, "0", window);
        Long count = redisTemplate.opsForValue().increment(redisKey);

        if (count != null && count > limit) {
            throw new TooManyRequestsException(
                    "Too many attempts. Please wait a few minutes and try again."
            );
        }
    }
}
