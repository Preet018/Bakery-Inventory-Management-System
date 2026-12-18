package com.bakery.inventory.controller;

import com.bakery.inventory.dto.auth.EmailVerificationRequest;
import com.bakery.inventory.dto.auth.LoginRequest;
import com.bakery.inventory.dto.auth.LoginResponse;
import com.bakery.inventory.dto.auth.PasswordChangeRequest;
import com.bakery.inventory.dto.useraccount.AccountDeleteRequest;
import com.bakery.inventory.dto.useraccount.AccountRegistrationRequest;
import com.bakery.inventory.security.CustomUserDetails;
import com.bakery.inventory.security.RateLimiter;
import com.bakery.inventory.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Validated
public class AuthController {
    private static final Duration RATE_WINDOW = Duration.ofMinutes(15);

    private final AuthService authService;
    private final RateLimiter rateLimiter;

    @PostMapping("/register")
    public ResponseEntity<String> registerCustomer(HttpServletRequest httpRequest, @Valid @RequestBody AccountRegistrationRequest request) {
        limitOtpSendsPerIp(httpRequest);

        authService.registerCustomer(request);

        return ResponseEntity.ok(
                "Verification code sent to your email. Please enter the OTP to complete registration."
        );
    }

    /** Completes a pending signup, or verifies an existing unverified account's email. */
    @PostMapping("/verify")
    public ResponseEntity<String> verify(@Valid @RequestBody EmailVerificationRequest request) {
        rateLimiter.check("verify:" + request.getEmail().trim().toLowerCase(), 10, RATE_WINDOW);

        authService.verify(request);

        return ResponseEntity.ok(
                "Email verified successfully. You can now log in."
        );
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<String> resendVerificationOtp(HttpServletRequest httpRequest, @NotBlank(message = "Email is required") @Email(message = "Email must be valid") @Size(max = 150, message = "Email must not exceed 150 characters") @RequestParam String email) {
        limitOtpSendsPerIp(httpRequest);

        authService.resendVerificationOtp(email);

        return ResponseEntity.ok(
                "A verification OTP has been sent to your email."
        );
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(HttpServletRequest httpRequest, @Valid @RequestBody LoginRequest request) {
        rateLimiter.check("login:ip:" + httpRequest.getRemoteAddr(), 30, RATE_WINDOW);
        rateLimiter.check("login:user:" + request.getUsernameOrEmail().trim().toLowerCase(), 10, RATE_WINDOW);

        return ResponseEntity.ok(
                authService.login(request)
        );
    }

    @PostMapping("/account-deletion/otp")
    public ResponseEntity<String> requestAccountDeletionOtp(Authentication authentication) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        authService.sendAccountDeletionOtp(userDetails.getUserId());

        return ResponseEntity.ok(
                "Account deletion OTP has been sent to your registered email."
        );
    }

    @DeleteMapping("/account")
    public ResponseEntity<String> deleteOwnAccount(Authentication authentication, @Valid @RequestBody AccountDeleteRequest request) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        authService.deleteOwnAccount(userDetails.getUserId(), request);

        return ResponseEntity.ok(
                "Account deleted successfully."
        );
    }

    // Generic response either way, so the endpoint can't be used to probe for accounts.
    @PostMapping("/password-reset/otp")
    public ResponseEntity<String> requestPasswordResetOtp(HttpServletRequest httpRequest, @NotBlank(message = "Username or email is required") @RequestParam String usernameOrEmail) {
        limitOtpSendsPerIp(httpRequest);

        authService.sendPasswordResetOtp(usernameOrEmail);

        return ResponseEntity.ok(
                "If an account exists for the provided information, a password reset OTP has been sent to the registered email."
        );
    }

    @PostMapping("/change-password")
    public ResponseEntity<String> changePassword(@Valid @RequestBody PasswordChangeRequest request) {
        rateLimiter.check("change-password:" + request.getUsernameOrEmail().trim().toLowerCase(), 10, RATE_WINDOW);

        authService.changePassword(request);

        return ResponseEntity.ok(
                "Password changed successfully. Please log in with your new password."
        );
    }

    // shortcut: uses the socket address, so behind a reverse proxy every client shares one limit; read X-Forwarded-For from a trusted proxy if deployed that way.
    private void limitOtpSendsPerIp(HttpServletRequest httpRequest) {
        rateLimiter.check("otp-send:ip:" + httpRequest.getRemoteAddr(), 10, RATE_WINDOW);
    }
}
