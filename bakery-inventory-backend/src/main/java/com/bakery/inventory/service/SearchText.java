package com.bakery.inventory.service;

/** Reads a back-office search box: blank means no filter, and "#12" or "12" also matches record number 12. */
final class SearchText {

    private SearchText() {
    }

    static String text(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    static Integer id(String raw) {
        String text = text(raw);
        if (text == null) {
            return null;
        }

        String digits = text.startsWith("#") ? text.substring(1).trim() : text;
        if (digits.isEmpty() || digits.length() > 9 || !digits.chars().allMatch(Character::isDigit)) {
            return null;
        }

        return Integer.valueOf(digits);
    }
}
