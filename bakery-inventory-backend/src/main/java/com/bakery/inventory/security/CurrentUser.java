package com.bakery.inventory.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The account behind the request being handled. */
public final class CurrentUser {
    private CurrentUser() {
    }

    /** The signed-in username, or null when nobody is signed in (e.g. a Razorpay webhook). */
    public static String username() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }

        return authentication.getName();
    }
}
