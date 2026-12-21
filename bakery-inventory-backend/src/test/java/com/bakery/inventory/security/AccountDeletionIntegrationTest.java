package com.bakery.inventory.security;

import com.bakery.inventory.entity.OtpPurpose;
import com.bakery.inventory.entity.RoleName;
import com.bakery.inventory.entity.UserAccount;
import com.bakery.inventory.repository.RoleRepository;
import com.bakery.inventory.repository.UserAccountRepository;
import com.bakery.inventory.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A customer deleting their own account, over real HTTP, Redis and database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountDeletionIntegrationTest {

    private static final String PASSWORD = "Original#123";

    @MockitoBean
    private EmailService emailService;

    @Autowired private MockMvc mockMvc;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private StringRedisTemplate redisTemplate;

    private UserAccount customer;
    private String email;

    @BeforeEach
    void setUp() {
        // Earlier runs may have used up the per-IP login and code-sending budgets.
        redisTemplate.delete(redisTemplate.keys("ratelimit:*"));

        String unique = UUID.randomUUID().toString().substring(0, 8);
        email = "delete_" + unique + "@example.com";

        customer = new UserAccount();
        customer.setUsername("delete_" + unique);
        customer.setEmail(email);
        customer.setPasswordHash(passwordEncoder.encode(PASSWORD));
        customer.setEmailVerified(true);
        customer.setActive(true);
        customer.setRole(roleRepository.findByName(RoleName.CUSTOMER.name()).orElseThrow());
        customer = userAccountRepository.save(customer);
    }

    private String login() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usernameOrEmail\":\"" + customer.getUsername() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void deletingTheAccountDeactivatesItFreesTheEmailAndEndsTheSession() throws Exception {
        String accessToken = login();

        mockMvc.perform(post("/api/auth/account-deletion/otp").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());
        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtpEmail(eq(email), otp.capture(), eq(OtpPurpose.ACCOUNT_DELETION));

        mockMvc.perform(delete("/api/auth/account")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\",\"otp\":\"" + otp.getValue() + "\"}"))
                .andExpect(status().isOk());

        UserAccount deleted = userAccountRepository.findById(customer.getId()).orElseThrow();
        assertFalse(deleted.isActive());
        assertNull(deleted.getEmail(), "the email is cleared so it no longer identifies the person");

        // The session that deleted the account no longer works.
        mockMvc.perform(get("/api/orders/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());

        // The freed email can be used to sign up again.
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"again_" + customer.getUsername().substring(7)
                                + "\",\"password\":\"Another#123\",\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void aWrongCodeLeavesTheAccountUntouched() throws Exception {
        String accessToken = login();

        mockMvc.perform(delete("/api/auth/account")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\",\"otp\":\"000000\"}"))
                .andExpect(status().isBadRequest());

        UserAccount unchanged = userAccountRepository.findById(customer.getId()).orElseThrow();
        assertTrue(unchanged.isActive());
        assertEquals(email, unchanged.getEmail());
    }
}
