package com.bakery.inventory.service;

import com.bakery.inventory.RedisTestSupport;
import com.bakery.inventory.entity.OtpPurpose;
import com.bakery.inventory.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class OtpServiceImplTest {

    private static final String EMAIL = "user@example.com";

    private StringRedisTemplate redis;
    private EmailService emailService;
    private OtpServiceImpl otpService;

    @BeforeEach
    void setUp() {
        redis = RedisTestSupport.cleanTemplate();
        emailService = mock(EmailService.class);
        otpService = new OtpServiceImpl(redis, emailService);
    }

    private String issueOtp(OtpPurpose purpose) {
        otpService.generateAndSendOtp(EMAIL, purpose);

        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendOtpEmail(eq(EMAIL), otp.capture(), eq(purpose));
        return otp.getValue();
    }

    @Test
    void verifyOtp_shouldAcceptCorrectCodeOnlyOnce() {
        String otp = issueOtp(OtpPurpose.EMAIL_VERIFICATION);

        assertTrue(otp.matches("\\d{6}"));
        assertTrue(otpService.verifyOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION, otp));
        assertFalse(otpService.verifyOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION, otp));
    }

    @Test
    void verifyOtp_shouldMatchEmailCaseInsensitivelyAndKeepPurposesSeparate() {
        String otp = issueOtp(OtpPurpose.PASSWORD_RESET);

        assertFalse(otpService.verifyOtp(EMAIL, OtpPurpose.ACCOUNT_DELETION, otp));
        assertTrue(otpService.verifyOtp(" User@Example.com ", OtpPurpose.PASSWORD_RESET, otp));
    }

    @Test
    void verifyOtp_shouldBurnCodeAfterMaxWrongAttempts() {
        String otp = issueOtp(OtpPurpose.EMAIL_VERIFICATION);
        String wrong = otp.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < OtpServiceImpl.MAX_ATTEMPTS; i++) {
            assertFalse(otpService.verifyOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION, wrong));
        }

        assertFalse(otpService.verifyOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION, otp));
    }

    @Test
    void verifyOtp_shouldAcceptCorrectCodeAfterFewerWrongAttempts() {
        String otp = issueOtp(OtpPurpose.EMAIL_VERIFICATION);
        String wrong = otp.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < OtpServiceImpl.MAX_ATTEMPTS - 1; i++) {
            assertFalse(otpService.verifyOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION, wrong));
        }

        assertTrue(otpService.verifyOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION, otp));
    }

    @Test
    void generateAndSendOtp_shouldEnforceResendCooldownAndSetExpiry() {
        issueOtp(OtpPurpose.EMAIL_VERIFICATION);

        assertThrows(BadRequestException.class,
                () -> otpService.generateAndSendOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION));

        verify(emailService, times(1)).sendOtpEmail(anyString(), anyString(), any());

        Long ttl = redis.getExpire("otp:EMAIL_VERIFICATION:" + EMAIL);
        assertTrue(ttl > 0 && ttl <= OtpServiceImpl.OTP_EXPIRY_SECONDS);
    }

    @Test
    void verifyOtp_shouldRejectWhenNoCodeWasIssued() {
        assertFalse(otpService.verifyOtp(EMAIL, OtpPurpose.EMAIL_VERIFICATION, "123456"));
        assertFalse(otpService.verifyOtp(null, OtpPurpose.EMAIL_VERIFICATION, "123456"));
    }
}
