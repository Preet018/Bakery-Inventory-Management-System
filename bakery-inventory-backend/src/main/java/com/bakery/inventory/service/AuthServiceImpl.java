package com.bakery.inventory.service;

import com.bakery.inventory.dto.auth.EmailVerificationRequest;
import com.bakery.inventory.dto.auth.LoginRequest;
import com.bakery.inventory.dto.auth.LoginResponse;
import com.bakery.inventory.dto.auth.PasswordChangeRequest;
import com.bakery.inventory.dto.auth.PendingRegistration;
import com.bakery.inventory.dto.useraccount.AccountDeleteRequest;
import com.bakery.inventory.dto.useraccount.AccountRegistrationRequest;
import com.bakery.inventory.entity.OtpPurpose;
import com.bakery.inventory.entity.Role;
import com.bakery.inventory.entity.RoleName;
import com.bakery.inventory.entity.UserAccount;
import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.EmailNotVerifiedException;
import com.bakery.inventory.exception.ResourceNotFoundException;
import com.bakery.inventory.repository.RoleRepository;
import com.bakery.inventory.repository.UserAccountRepository;
import com.bakery.inventory.dto.auth.AuthSession;
import com.bakery.inventory.security.CustomUserDetails;
import com.bakery.inventory.security.TokenStore;
import com.bakery.inventory.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
        private final UserAccountRepository userAccountRepository;
        private final RoleRepository roleRepository;
        private final PasswordEncoder passwordEncoder;
        private final OtpService otpService;
        private final PendingRegistrationStore pendingRegistrationStore;

        private final AuthenticationManager authenticationManager;
        private final JwtService jwtService;
        private final TokenStore tokenStore;

        @Override
        public void registerCustomer(AccountRegistrationRequest request) {
                String username = request.getUsername().trim();
                String email = request.getEmail().trim().toLowerCase();

                if (userAccountRepository.findByUsername(username).isPresent()) {
                        throw new BusinessRuleException(
                                        "Username is already registered.");
                }

                if (userAccountRepository.findByEmail(email).isPresent()) {
                        throw new BusinessRuleException(
                                        "Email is already registered.");
                }

                if (!pendingRegistrationStore.reserveUsername(username, email)) {
                        throw new BusinessRuleException(
                                        "Username is currently reserved for a pending registration. Please choose another username.");
                }

                Optional<PendingRegistration> previous = pendingRegistrationStore.findByEmail(email);

                // Throws while the 60 s resend cooldown is active, before anything is overwritten.
                otpService.generateAndSendOtp(email, OtpPurpose.EMAIL_VERIFICATION);

                previous.filter(p -> !p.username().equalsIgnoreCase(username))
                                .ifPresent(p -> pendingRegistrationStore.releaseUsername(p.username()));

                pendingRegistrationStore.save(new PendingRegistration(
                                username,
                                email,
                                passwordEncoder.encode(request.getPassword())));
        }

        @Override
        @Transactional
        public void registerInventoryManager(AccountRegistrationRequest request) {
                String username = request.getUsername().trim();

                String email = request.getEmail().trim().toLowerCase();

                if (userAccountRepository.findByUsername(username).isPresent()) {
                        throw new BusinessRuleException(
                                        "Username is already registered.");
                }

                if (userAccountRepository.findByEmail(email).isPresent()) {
                        throw new BusinessRuleException(
                                        "Email is already registered.");
                }

                Role inventoryManagerRole = roleRepository
                                .findByName(RoleName.INVENTORY_MANAGER.name())
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Inventory Manager role is not configured."));

                UserAccount user = new UserAccount();

                user.setUsername(username);
                user.setPasswordHash(passwordEncoder.encode(request.getPassword()));

                user.setEmail(email);
                user.setEmailVerified(false);

                user.setActive(true);
                user.setRole(inventoryManagerRole);

                userAccountRepository.save(user);
        }

        @Override
        public AuthSession login(LoginRequest request) {
                String identifier = request.getUsernameOrEmail().trim();

                if (identifier.contains("@")) {
                        identifier = identifier.toLowerCase();
                }

                Authentication authentication = authenticationManager
                                .authenticate(
                                                new UsernamePasswordAuthenticationToken(
                                                                identifier,
                                                                request.getPassword()));

                CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

                if (!userDetails.isEmailVerified()) {
                        throw new EmailNotVerifiedException(
                                        "Your email is not verified. Please verify your email before logging in.");
                }

                return startSession(userDetails);
        }

        @Override
        @Transactional(readOnly = true)
        public AuthSession refresh(String refreshToken) {
                UserAccount user = tokenStore.consumeRefreshToken(refreshToken)
                                .flatMap(userAccountRepository::findById)
                                .filter(account -> account.isActive() && account.isEmailVerified())
                                .orElseThrow(() -> new BadCredentialsException(
                                                "Your session has expired. Please log in again."));

                return startSession(new CustomUserDetails(user));
        }

        @Override
        public void logout(String refreshToken, String accessToken) {
                tokenStore.revokeRefreshToken(refreshToken);

                if (accessToken == null) {
                        return;
                }

                try {
                        Claims claims = jwtService.parse(accessToken);
                        tokenStore.revokeAccessToken(claims.getId(), claims.getExpiration().toInstant());
                } catch (JwtException | IllegalArgumentException alreadyInvalid) {
                        // Nothing to revoke.
                }
        }

        private AuthSession startSession(CustomUserDetails userDetails) {
                LoginResponse response = new LoginResponse(
                                jwtService.generateToken(userDetails),
                                "Bearer",
                                jwtService.getExpirationInSeconds(),
                                userDetails.getUsername(),
                                userDetails.getRoleName());

                return new AuthSession(response, tokenStore.issueRefreshToken(userDetails.getUserId()));
        }

        /**
         * Completes a pending customer signup, or verifies the email of an existing unverified
         * account (inventory managers are created unverified by the admin).
         */
        @Override
        @Transactional
        public void verify(EmailVerificationRequest request) {
                String email = request.getEmail().trim().toLowerCase();

                Optional<PendingRegistration> pendingOpt = pendingRegistrationStore.findByEmail(email);

                if (pendingOpt.isPresent()) {
                        completeRegistration(pendingOpt.get(), request.getOtp());
                        return;
                }

                UserAccount user = findUnverifiedUser(email);

                if (!otpService.verifyOtp(email, OtpPurpose.EMAIL_VERIFICATION, request.getOtp())) {
                        throw new BadRequestException(
                                        "Invalid or expired verification OTP.");
                }

                user.setEmailVerified(true);

                userAccountRepository.save(user);
        }

        @Override
        public void resendVerificationOtp(String email) {
                String normalizedEmail = email.trim().toLowerCase();

                Optional<PendingRegistration> pendingOpt = pendingRegistrationStore.findByEmail(normalizedEmail);

                if (pendingOpt.isEmpty()) {
                        findUnverifiedUser(normalizedEmail);
                }

                otpService.generateAndSendOtp(normalizedEmail, OtpPurpose.EMAIL_VERIFICATION);

                // Keep the signup alive as long as the user keeps asking for codes.
                pendingOpt.ifPresent(pendingRegistrationStore::save);
        }

        private void completeRegistration(PendingRegistration pending, String otp) {
                if (!otpService.verifyOtp(pending.email(), OtpPurpose.EMAIL_VERIFICATION, otp)) {
                        throw new BadRequestException(
                                        "Invalid or expired verification OTP.");
                }

                if (userAccountRepository.findByUsername(pending.username()).isPresent()) {
                        pendingRegistrationStore.remove(pending);
                        throw new BusinessRuleException(
                                        "Username is already registered.");
                }

                if (userAccountRepository.findByEmail(pending.email()).isPresent()) {
                        pendingRegistrationStore.remove(pending);
                        throw new BusinessRuleException(
                                        "Email is already registered.");
                }

                Role customerRole = roleRepository.findByName(RoleName.CUSTOMER.name())
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Customer role is not configured."));

                UserAccount user = new UserAccount();
                user.setUsername(pending.username());
                user.setEmail(pending.email());
                user.setPasswordHash(pending.passwordHash());
                user.setEmailVerified(true);
                user.setActive(true);
                user.setRole(customerRole);

                userAccountRepository.save(user);
                pendingRegistrationStore.remove(pending);
        }

        private UserAccount findUnverifiedUser(String email) {
                UserAccount user = userAccountRepository
                                .findByEmail(email)
                                .orElseThrow(() -> new BadRequestException(
                                                "No pending registration or unverified account found for this email. Please register again."));

                if (!user.isActive()) {
                        throw new BadRequestException(
                                        "This account is inactive.");
                }

                if (user.isEmailVerified()) {
                        throw new BadRequestException(
                                        "Email is already verified.");
                }

                return user;
        }

        @Override
        @Transactional
        public void sendAccountDeletionOtp(Integer userId) {
                UserAccount user = userAccountRepository
                                .findById(userId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "User account not found."));

                if (user.getRole().is(RoleName.ADMIN)) {
                        throw new BusinessRuleException(
                                        "The ADMIN account cannot be deleted.");
                }

                if (!user.isActive()) {
                        throw new BusinessRuleException(
                                        "This account is already inactive.");
                }

                if (!user.isEmailVerified()) {
                        throw new BusinessRuleException(
                                        "Email must be verified before requesting account deletion.");
                }

                if (user.getEmail() == null || user.getEmail().isBlank()) {
                        throw new BusinessRuleException(
                                        "This account does not have a valid email address.");
                }

                otpService.generateAndSendOtp(
                                user.getEmail(),
                                OtpPurpose.ACCOUNT_DELETION);
        }

        @Override
        @Transactional
        public void deleteOwnAccount(Integer userId, AccountDeleteRequest request) {
                UserAccount user = userAccountRepository
                                .findById(userId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "User account not found."));

                if (user.getRole().is(RoleName.ADMIN)) {
                        throw new BusinessRuleException(
                                        "The ADMIN account cannot be deleted.");
                }

                if (!user.isActive()) {
                        throw new BusinessRuleException(
                                        "This account is already inactive.");
                }

                if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
                        throw new BadRequestException(
                                        "Incorrect password.");
                }

                boolean otpValid = otpService.verifyOtp(user.getEmail(), OtpPurpose.ACCOUNT_DELETION, request.getOtp());

                if (!otpValid) {
                        throw new BadRequestException(
                                        "Invalid or expired account deletion OTP.");
                }

                user.setActive(false);
                user.setEmail(null);

                userAccountRepository.save(user);
                tokenStore.revokeAllSessions(user.getId());
        }

        // Unknown or inactive accounts return silently so the endpoint can't be used to probe for accounts.
        @Override
        @Transactional
        public void sendPasswordResetOtp(String usernameOrEmail) {
                Optional<UserAccount> userOpt = findByUsernameOrEmail(usernameOrEmail);

                if (userOpt.isEmpty() || !userOpt.get().isActive()) {
                        return;
                }

                otpService.generateAndSendOtp(userOpt.get().getEmail(), OtpPurpose.PASSWORD_RESET);
        }

        @Override
        @Transactional
        public void changePassword(PasswordChangeRequest request) {
                UserAccount user = findByUsernameOrEmail(request.getUsernameOrEmail())
                                .orElseThrow(() -> new BadRequestException(
                                                "No registered account found with the provided username or email."));

                if (!user.isActive()) {
                        throw new BadRequestException("This account is inactive.");
                }

                boolean otpValid = otpService.verifyOtp(user.getEmail(), OtpPurpose.PASSWORD_RESET, request.getOtp());
                if (!otpValid) {
                        throw new BadRequestException("Invalid or expired password reset OTP code.");
                }

                if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
                        throw new BadRequestException("New password cannot be the same as the current password.");
                }

                user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
                userAccountRepository.save(user);

                // Whoever knew the old password may still hold tokens; sign every device out.
                tokenStore.revokeAllSessions(user.getId());
        }

        private Optional<UserAccount> findByUsernameOrEmail(String usernameOrEmail) {
                String identifier = usernameOrEmail.trim();

                return identifier.contains("@")
                                ? userAccountRepository.findByEmail(identifier.toLowerCase())
                                : userAccountRepository.findByUsername(identifier);
        }
}
