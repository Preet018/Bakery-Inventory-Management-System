package com.bakery.inventory.service;

/** Shows enough of an address to recognise it ("ja***@example.com") without exposing it in logs or responses. */
public final class EmailMask {

    private EmailMask() {
    }

    public static String mask(String email) {
        if (email == null || email.isBlank()) {
            return "***";
        }

        int atIndex = email.indexOf('@');

        if (atIndex <= 1) {
            return "***" + email.substring(Math.max(0, atIndex));
        }

        String localPart = email.substring(0, atIndex);
        String domainPart = email.substring(atIndex);

        if (localPart.length() <= 2) {
            return localPart.charAt(0) + "***" + domainPart;
        }

        return localPart.substring(0, 2) + "***" + domainPart;
    }
}
