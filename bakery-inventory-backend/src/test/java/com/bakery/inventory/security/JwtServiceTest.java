package com.bakery.inventory.security;

import com.bakery.inventory.entity.Role;
import com.bakery.inventory.entity.UserAccount;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private JwtService jwtService;

    private final String secret =
            "VGhpcyBpcyBhIHZlcnkgbG9uZyBzZWNyZXQga2V5IHRoYXQgaXMgYXQgbGVhc3QgMzIgdG8gNjQ";

    @BeforeEach
    void setUp() {
        jwtService =
                new JwtService(
                        secret,
                        900000
                );
    }

    private CustomUserDetails createUser(
            boolean active
    ) {
        Role role =
                new Role();

        role.setId(1);
        role.setName("CUSTOMER");

        UserAccount user =
                new UserAccount();

        user.setId(1);
        user.setUsername("customer");
        user.setPasswordHash("encoded-password");
        user.setRole(role);
        user.setActive(active);
        user.setEmailVerified(true);

        return new CustomUserDetails(user);
    }

    @Test
    void generateToken_shouldCarryUserIdentityAndAUniqueId() {
        CustomUserDetails user =
                createUser(true);

        Claims first = jwtService.parse(jwtService.generateToken(user));
        Claims second = jwtService.parse(jwtService.generateToken(user));

        assertEquals("customer", first.getSubject());
        assertEquals(1, first.get("userId", Integer.class));
        assertEquals("CUSTOMER", first.get("role", String.class));
        assertNotNull(first.getId());
        assertNotEquals(first.getId(), second.getId());
    }

    @Test
    void parse_shouldRejectTokenSignedWithAnotherKey() {
        JwtService otherService = new JwtService(
                "QW5vdGhlciB2ZXJ5IGxvbmcgc2VjcmV0IGtleSB0aGF0IGlzIGF0IGxlYXN0IDMyIGJ5dGVz", 900000);

        String foreignToken = otherService.generateToken(createUser(true));

        assertThrows(JwtException.class, () -> jwtService.parse(foreignToken));
    }

    @Test
    void parse_shouldRejectExpiredToken() {
        JwtService expiringService = new JwtService(secret, -1000);

        String expiredToken = expiringService.generateToken(createUser(true));

        assertThrows(JwtException.class, () -> jwtService.parse(expiredToken));
    }
}
