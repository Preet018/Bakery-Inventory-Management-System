package com.bakery.inventory.dto.auth;

/** Signup details held in Redis until the email OTP is verified. */
public record PendingRegistration(String username, String email, String passwordHash) {
}
