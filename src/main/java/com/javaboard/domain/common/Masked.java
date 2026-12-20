package com.javaboard.domain.common;

/**
 * Text with most of it hidden: enough for a member to recognize their own account, not to learn someone else's
 * (the username offered when linking an SNS account, the SNS account's email kept with the link).
 */
public final class Masked {

    private Masked() {
    }

    /** The first few characters, the rest as {@code *} ({@code member1} → {@code me*****}); null stays null. */
    public static String text(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        int shown = Math.min(3, Math.max(1, value.length() / 3));
        return value.substring(0, shown) + "*".repeat(value.length() - shown);
    }

    /** An email with its name part hidden and its domain shown ({@code abcdef@gmail.com} → {@code ab****@gmail.com}). */
    public static String email(String value) {
        if (value == null) {
            return null;
        }
        int at = value.lastIndexOf('@');
        return at <= 0 ? text(value) : text(value.substring(0, at)) + value.substring(at);
    }
}
