package com.bakery.inventory.service;

import com.bakery.inventory.entity.OtpPurpose;
import com.bakery.inventory.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.List;

/**
 * One OTP per (purpose, email) lives in a Redis hash {code, attempts} that expires on its own,
 * so there is no table and no cleanup job. Both scripts run atomically inside Redis.
 */
@Service
@RequiredArgsConstructor
public class OtpServiceImpl implements OtpService {

    static final int OTP_EXPIRY_SECONDS = 5 * 60;
    static final int MAX_ATTEMPTS = 5;
    static final int RESEND_COOLDOWN_SECONDS = 60;

    // KEYS: otp hash, cooldown flag. ARGV: code, expiry, cooldown. Returns 0 while the cooldown flag exists.
    private static final RedisScript<Long> ISSUE = RedisScript.of("""
            if not redis.call('SET', KEYS[2], '1', 'NX', 'EX', ARGV[3]) then return 0 end
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'code', ARGV[1], 'attempts', 0)
            redis.call('EXPIRE', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    // KEYS: otp hash. ARGV: submitted code, max attempts. A match or the last allowed miss deletes the OTP.
    private static final RedisScript<Long> CHECK = RedisScript.of("""
            local code = redis.call('HGET', KEYS[1], 'code')
            if not code then return 0 end
            local attempts = redis.call('HINCRBY', KEYS[1], 'attempts', 1)
            if code == ARGV[1] then redis.call('DEL', KEYS[1]) return 1 end
            if attempts >= tonumber(ARGV[2]) then redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final EmailService emailService;

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public void generateAndSendOtp(String email, OtpPurpose purpose) {
        String normalizedEmail = normalize(email);
        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));

        Long issued = redisTemplate.execute(
                ISSUE,
                List.of(otpKey(purpose, normalizedEmail), cooldownKey(purpose, normalizedEmail)),
                otp,
                String.valueOf(OTP_EXPIRY_SECONDS),
                String.valueOf(RESEND_COOLDOWN_SECONDS)
        );

        if (issued == null || issued == 0) {
            throw new BadRequestException(
                    "Please wait before requesting another OTP."
            );
        }

        emailService.sendOtpEmail(normalizedEmail, otp, purpose);
    }

    @Override
    public boolean verifyOtp(String email, OtpPurpose purpose, String otp) {
        if (email == null || otp == null) {
            return false;
        }

        Long matched = redisTemplate.execute(
                CHECK,
                List.of(otpKey(purpose, normalize(email))),
                otp.trim(),
                String.valueOf(MAX_ATTEMPTS)
        );

        return matched != null && matched == 1;
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase();
    }

    private static String otpKey(OtpPurpose purpose, String email) {
        return "otp:" + purpose + ":" + email;
    }

    private static String cooldownKey(OtpPurpose purpose, String email) {
        return "otp:cooldown:" + purpose + ":" + email;
    }
}
