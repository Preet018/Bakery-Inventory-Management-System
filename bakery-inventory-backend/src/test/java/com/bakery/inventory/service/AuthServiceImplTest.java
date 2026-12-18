package com.bakery.inventory.service;

import com.bakery.inventory.dto.auth.AuthSession;
import com.bakery.inventory.dto.auth.LoginRequest;
import com.bakery.inventory.dto.auth.LoginResponse;
import com.bakery.inventory.entity.Role;
import com.bakery.inventory.entity.UserAccount;
import com.bakery.inventory.exception.EmailNotVerifiedException;
import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.security.CustomUserDetails;
import com.bakery.inventory.security.JwtService;
import com.bakery.inventory.security.TokenStore;
import com.bakery.inventory.entity.OtpPurpose;
import com.bakery.inventory.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.bakery.inventory.dto.auth.EmailVerificationRequest;
import com.bakery.inventory.dto.auth.PendingRegistration;
import com.bakery.inventory.dto.useraccount.AccountRegistrationRequest;
import com.bakery.inventory.repository.RoleRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

        @Mock
        private AuthenticationManager authenticationManager;

        @Mock
        private JwtService jwtService;

        @Mock
        private Authentication authentication;

        @Mock
        private UserAccountRepository userAccountRepository;

        @Mock
        private RoleRepository roleRepository;

        @Mock
        private PasswordEncoder passwordEncoder;

        @Mock
        private OtpService otpService;

        @Mock
        private PendingRegistrationStore pendingRegistrationStore;

        @Mock
        private TokenStore tokenStore;

        @InjectMocks
        private AuthServiceImpl authService;

        private UserAccount createUser(
                        Integer id,
                        String username,
                        String roleName,
                        boolean active,
                        boolean emailVerified) {
                Role role = new Role();
                role.setId(1);
                role.setName(roleName);

                UserAccount user = new UserAccount();
                user.setId(id);
                user.setUsername(username);
                user.setEmail(username + "@test.com");
                user.setActive(active);
                user.setEmailVerified(emailVerified);
                user.setRole(role);

                return user;
        }

        @Test
        void login_shouldReturnToken_whenCredentialsAreValid() {

                UserAccount user = createUser(
                                1,
                                "customer",
                                "CUSTOMER",
                                true,
                                true);

                CustomUserDetails userDetails = new CustomUserDetails(user);

                LoginRequest request = new LoginRequest(
                                "customer",
                                "password123");

                when(authenticationManager.authenticate(any()))
                                .thenReturn(authentication);

                when(authentication.getPrincipal())
                                .thenReturn(userDetails);

                when(jwtService.generateToken(userDetails))
                                .thenReturn("jwt-token");

                when(jwtService.getExpirationInSeconds())
                                .thenReturn(3600L);

                when(tokenStore.issueRefreshToken(1))
                                .thenReturn("refresh-token");

                AuthSession session = authService.login(request);
                LoginResponse response = session.response();

                assertEquals("refresh-token", session.refreshToken());

                assertNotNull(response);
                assertEquals("jwt-token", response.getAccessToken());
                assertEquals("Bearer", response.getTokenType());
                assertEquals(3600L, response.getExpiresIn());
                assertEquals("customer", response.getUsername());
                assertEquals("CUSTOMER", response.getRole());

                verify(authenticationManager)
                                .authenticate(any());

                verify(jwtService)
                                .generateToken(userDetails);
        }

        @Test
        void login_shouldThrowException_whenCredentialsAreInvalid() {

                LoginRequest request = new LoginRequest(
                                "customer",
                                "wrong-password");

                when(authenticationManager.authenticate(any()))
                                .thenThrow(
                                                new BadCredentialsException(
                                                                "Bad credentials"));

                assertThrows(
                                BadCredentialsException.class,
                                () -> authService.login(request));

                // CHANGE: JWT must not be generated after authentication failure.
                verify(jwtService, never())
                                .generateToken(any());
        }

        @Test
        void login_shouldThrowException_whenEmailIsNotVerified() {

                UserAccount user = createUser(
                                1,
                                "customer",
                                "CUSTOMER",
                                true,
                                false);

                CustomUserDetails userDetails = new CustomUserDetails(user);

                LoginRequest request = new LoginRequest(
                                "customer",
                                "password123");

                when(authenticationManager.authenticate(any()))
                                .thenReturn(authentication);

                when(authentication.getPrincipal())
                                .thenReturn(userDetails);

                EmailNotVerifiedException exception = assertThrows(
                                EmailNotVerifiedException.class,
                                () -> authService.login(request));

                assertEquals(
                                "Your email is not verified. Please verify your email before logging in.",
                                exception.getMessage());

                verify(jwtService, never())
                                .generateToken(any());
        }

        @Test
        void sendPasswordResetOtp_shouldGenerateOtp_whenUserExistsAndIsActive() {
                UserAccount user = createUser(1, "customer", "CUSTOMER", true, true);
                when(userAccountRepository.findByUsername("customer")).thenReturn(Optional.of(user));

                authService.sendPasswordResetOtp("customer");

                verify(otpService).generateAndSendOtp("customer@test.com", OtpPurpose.PASSWORD_RESET);
        }

        @Test
        void sendPasswordResetOtp_shouldReturnGracefully_whenUserDoesNotExist() {
                when(userAccountRepository.findByUsername("nonexistent")).thenReturn(Optional.empty());

                assertDoesNotThrow(() -> authService.sendPasswordResetOtp("nonexistent"));

                verify(otpService, never()).generateAndSendOtp(any(), any());
        }

        @Test
        void sendPasswordResetOtp_shouldReturnGracefully_whenUserIsInactive() {
                UserAccount user = createUser(1, "inactive_user", "CUSTOMER", false, true);
                when(userAccountRepository.findByUsername("inactive_user")).thenReturn(Optional.of(user));

                assertDoesNotThrow(() -> authService.sendPasswordResetOtp("inactive_user"));

                verify(otpService, never()).generateAndSendOtp(any(), any());
        }

        @Test
        void registerCustomer_shouldSaveToPendingStoreAndSendOtp_withoutCreatingUserAccount() {
                AccountRegistrationRequest request = new AccountRegistrationRequest();
                request.setUsername("newuser");
                request.setEmail("NewUser@Example.com");
                request.setPassword("password123");

                when(userAccountRepository.findByUsername("newuser")).thenReturn(Optional.empty());
                when(userAccountRepository.findByEmail("newuser@example.com")).thenReturn(Optional.empty());
                when(pendingRegistrationStore.reserveUsername("newuser", "newuser@example.com")).thenReturn(true);
                when(pendingRegistrationStore.findByEmail("newuser@example.com")).thenReturn(Optional.empty());
                when(passwordEncoder.encode("password123")).thenReturn("hashedValue");

                authService.registerCustomer(request);

                verify(otpService).generateAndSendOtp("newuser@example.com", OtpPurpose.EMAIL_VERIFICATION);
                verify(pendingRegistrationStore).save(
                                new PendingRegistration("newuser", "newuser@example.com", "hashedValue"));
                verify(userAccountRepository, never()).save(any());
        }

        @Test
        void registerCustomer_shouldRejectUsernameReservedByAnotherEmail() {
                AccountRegistrationRequest request = new AccountRegistrationRequest();
                request.setUsername("taken");
                request.setEmail("second@example.com");
                request.setPassword("password123");

                when(userAccountRepository.findByUsername("taken")).thenReturn(Optional.empty());
                when(userAccountRepository.findByEmail("second@example.com")).thenReturn(Optional.empty());
                when(pendingRegistrationStore.reserveUsername("taken", "second@example.com")).thenReturn(false);

                assertThrows(BusinessRuleException.class, () -> authService.registerCustomer(request));

                verifyNoInteractions(otpService);
                verify(pendingRegistrationStore, never()).save(any());
        }

        @Test
        void registerCustomer_shouldKeepPendingSignupWhenOtpCooldownIsActive() {
                AccountRegistrationRequest request = new AccountRegistrationRequest();
                request.setUsername("newuser");
                request.setEmail("newuser@example.com");
                request.setPassword("password123");

                when(userAccountRepository.findByUsername("newuser")).thenReturn(Optional.empty());
                when(userAccountRepository.findByEmail("newuser@example.com")).thenReturn(Optional.empty());
                when(pendingRegistrationStore.reserveUsername("newuser", "newuser@example.com")).thenReturn(true);
                doThrow(new BadRequestException("Please wait before requesting another OTP."))
                                .when(otpService).generateAndSendOtp("newuser@example.com", OtpPurpose.EMAIL_VERIFICATION);

                assertThrows(BadRequestException.class, () -> authService.registerCustomer(request));

                verify(pendingRegistrationStore, never()).save(any());
        }

        @Test
        void verify_shouldCreateUserAccount_whenPendingSignupOtpIsValid() {
                PendingRegistration pending = new PendingRegistration("newuser", "newuser@example.com", "hashedPassword");

                Role role = new Role();
                role.setId(1);
                role.setName("CUSTOMER");

                when(pendingRegistrationStore.findByEmail("newuser@example.com")).thenReturn(Optional.of(pending));
                when(otpService.verifyOtp("newuser@example.com", OtpPurpose.EMAIL_VERIFICATION, "123456")).thenReturn(true);
                when(userAccountRepository.findByUsername("newuser")).thenReturn(Optional.empty());
                when(userAccountRepository.findByEmail("newuser@example.com")).thenReturn(Optional.empty());
                when(roleRepository.findByName("CUSTOMER")).thenReturn(Optional.of(role));

                authService.verify(new EmailVerificationRequest("newuser@example.com", "123456"));

                verify(userAccountRepository).save(argThat(user -> user.getUsername().equals("newuser") &&
                                user.getEmail().equals("newuser@example.com") &&
                                user.getPasswordHash().equals("hashedPassword") &&
                                user.isEmailVerified() &&
                                user.isActive()));
                verify(pendingRegistrationStore).remove(pending);
        }

        @Test
        void verify_shouldThrowAndKeepPendingSignup_whenOtpIsInvalid() {
                PendingRegistration pending = new PendingRegistration("newuser", "newuser@example.com", "hashedPassword");

                when(pendingRegistrationStore.findByEmail("newuser@example.com")).thenReturn(Optional.of(pending));
                when(otpService.verifyOtp("newuser@example.com", OtpPurpose.EMAIL_VERIFICATION, "999999")).thenReturn(false);

                assertThrows(BadRequestException.class,
                                () -> authService.verify(new EmailVerificationRequest("newuser@example.com", "999999")));

                verify(userAccountRepository, never()).save(any());
                verify(pendingRegistrationStore, never()).remove(any());
        }

        @Test
        void verify_shouldVerifyExistingUnverifiedManager_whenNoPendingSignup() {
                UserAccount manager = createUser(5, "manager", "INVENTORY_MANAGER", true, false);

                when(pendingRegistrationStore.findByEmail("manager@test.com")).thenReturn(Optional.empty());
                when(userAccountRepository.findByEmail("manager@test.com")).thenReturn(Optional.of(manager));
                when(otpService.verifyOtp("manager@test.com", OtpPurpose.EMAIL_VERIFICATION, "123456")).thenReturn(true);

                authService.verify(new EmailVerificationRequest("manager@test.com", "123456"));

                assertTrue(manager.isEmailVerified());
                verify(userAccountRepository).save(manager);
        }

        @Test
        void resendVerificationOtp_shouldRefreshPendingSignup() {
                PendingRegistration pending = new PendingRegistration("newuser", "newuser@example.com", "hashedPassword");

                when(pendingRegistrationStore.findByEmail("newuser@example.com")).thenReturn(Optional.of(pending));

                authService.resendVerificationOtp("newuser@example.com");

                verify(otpService).generateAndSendOtp("newuser@example.com", OtpPurpose.EMAIL_VERIFICATION);
                verify(pendingRegistrationStore).save(pending);
        }
}
