package com.bakery.inventory.security;

import com.bakery.inventory.entity.OtpPurpose;
import com.bakery.inventory.entity.RoleName;
import com.bakery.inventory.entity.UserAccount;
import com.bakery.inventory.repository.RoleRepository;
import com.bakery.inventory.repository.UserAccountRepository;
import com.bakery.inventory.service.EmailService;
import jakarta.servlet.http.Cookie;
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
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sign-in, refresh, sign-out and password change over real HTTP, Redis and database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthSessionIntegrationTest {

    private static final String PASSWORD = "Original#123";

    @MockitoBean
    private EmailService emailService;

    @Autowired private MockMvc mockMvc;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private StringRedisTemplate redisTemplate;

    private UserAccount customer;

    @BeforeEach
    void setUp() {
        // Earlier runs may have used up the per-IP login budget.
        redisTemplate.delete(redisTemplate.keys("ratelimit:*"));

        String unique = UUID.randomUUID().toString().substring(0, 8);

        customer = new UserAccount();
        customer.setUsername("session_" + unique);
        customer.setEmail("session_" + unique + "@example.com");
        customer.setPasswordHash(passwordEncoder.encode(PASSWORD));
        customer.setEmailVerified(true);
        customer.setActive(true);
        customer.setRole(roleRepository.findByName(RoleName.CUSTOMER.name()).orElseThrow());
        customer = userAccountRepository.save(customer);
    }

    private record Session(String accessToken, Cookie refreshCookie) {
    }

    private Session read(MvcResult result) throws Exception {
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("SameSite=Strict"));
        assertTrue(setCookie.contains("Path=/api/auth"));

        String body = result.getResponse().getContentAsString();
        String accessToken = body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");

        return new Session(accessToken, result.getResponse().getCookie("refresh_token"));
    }

    private Session login(String password) throws Exception {
        return read(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usernameOrEmail\":\"" + customer.getUsername() + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn());
    }

    private int ownOrders(String accessToken) throws Exception {
        return mockMvc.perform(get("/api/orders/me").header("Authorization", "Bearer " + accessToken))
                .andReturn().getResponse().getStatus();
    }

    private int refreshStatus(Cookie cookie) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh").cookie(cookie)).andReturn().getResponse().getStatus();
    }

    @Test
    void refreshRotatesTheTokenAndLogoutEndsTheSession() throws Exception {
        Session first = login(PASSWORD);
        assertEquals(200, ownOrders(first.accessToken()));

        Session second = read(mockMvc.perform(post("/api/auth/refresh").cookie(first.refreshCookie()))
                .andExpect(status().isOk())
                .andReturn());
        assertNotEquals(first.refreshCookie().getValue(), second.refreshCookie().getValue());
        assertEquals(200, ownOrders(second.accessToken()));

        // A refresh token works once.
        assertEquals(401, refreshStatus(first.refreshCookie()));

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + second.accessToken())
                        .cookie(second.refreshCookie()))
                .andExpect(status().isNoContent())
                .andExpect(result -> assertTrue(result.getResponse().getHeader("Set-Cookie").contains("Max-Age=0")));

        assertEquals(401, ownOrders(second.accessToken()));
        assertEquals(401, refreshStatus(second.refreshCookie()));
    }

    @Test
    void changingThePasswordSignsOutEveryDevice() throws Exception {
        Session laptop = login(PASSWORD);
        Session phone = login(PASSWORD);

        mockMvc.perform(post("/api/auth/password-reset/otp").param("usernameOrEmail", customer.getUsername()))
                .andExpect(status().isOk());

        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtpEmail(eq(customer.getEmail()), otp.capture(), eq(OtpPurpose.PASSWORD_RESET));

        // Revocation has one-second granularity; tokens from the same second as the change would survive.
        Thread.sleep(1100);

        mockMvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usernameOrEmail\":\"" + customer.getUsername() + "\",\"otp\":\"" + otp.getValue()
                                + "\",\"newPassword\":\"Changed#456\"}"))
                .andExpect(status().isOk());

        assertEquals(401, ownOrders(laptop.accessToken()));
        assertEquals(401, ownOrders(phone.accessToken()));
        assertEquals(401, refreshStatus(laptop.refreshCookie()));

        Thread.sleep(1100);
        assertEquals(200, ownOrders(login("Changed#456").accessToken()));
    }
}
