package com.bakery.inventory.dto.auth;

/** What a sign-in or refresh produces: the JSON body, plus a refresh token that travels only in an httpOnly cookie. */
public record AuthSession(LoginResponse response, String refreshToken) {
}
