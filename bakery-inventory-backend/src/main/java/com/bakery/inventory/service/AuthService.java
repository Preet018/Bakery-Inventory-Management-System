package com.bakery.inventory.service;

import com.bakery.inventory.dto.auth.AuthSession;
import com.bakery.inventory.dto.auth.EmailVerificationRequest;
import com.bakery.inventory.dto.auth.LoginRequest;
import com.bakery.inventory.dto.auth.LoginResponse;
import com.bakery.inventory.dto.auth.PasswordChangeRequest;
import com.bakery.inventory.dto.useraccount.AccountDeleteRequest;
import com.bakery.inventory.dto.useraccount.AccountRegistrationRequest;

public interface AuthService {
    void registerCustomer(AccountRegistrationRequest request);

    void registerInventoryManager(AccountRegistrationRequest request);

    AuthSession login(LoginRequest request);

    /** Swaps a refresh token (single use) for a new access token and a new refresh token. */
    AuthSession refresh(String refreshToken);

    /** Ends this device's session; either token may be missing or already invalid. */
    void logout(String refreshToken, String accessToken);

    void verify(EmailVerificationRequest request);

    void resendVerificationOtp(String email);

    void sendAccountDeletionOtp(Integer userId);

    void deleteOwnAccount(Integer userId, AccountDeleteRequest request);

    void sendPasswordResetOtp(String usernameOrEmail);

    void changePassword(PasswordChangeRequest request);
}
