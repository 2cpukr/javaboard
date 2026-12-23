package com.javaboard.domain.collection;

import java.security.SecureRandom;
import java.util.regex.Pattern;

/**
 * The part of a collection's address that names it: ten random letters and digits, telling nothing about its member, or
 * what the member chose.
 */
public final class CollectionKey {

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int LENGTH = 10;
    private static final Pattern FORM = Pattern.compile("[A-Za-z0-9]{" + LENGTH + "}");
    private static final Pattern CHOSEN = Pattern.compile("[a-z0-9][a-z0-9-]{1,18}[a-z0-9]");
    private static final SecureRandom RANDOM = new SecureRandom();

    private CollectionKey() {
    }

    public static String generate() {
        return RANDOM.ints(LENGTH, 0, LETTERS.length())
                .collect(StringBuilder::new, (key, at) -> key.append(LETTERS.charAt(at)), StringBuilder::append).toString();
    }

    /** Whether the value has the form of a key (checked before looking it up). */
    public static boolean wellFormed(String value) {
        return value != null && (FORM.matcher(value).matches() || choosable(value));
    }

    /** Whether a member may choose it, by its form: 3 to 20 small letters, digits and hyphens between them. */
    public static boolean choosable(String value) {
        return CHOSEN.matcher(value).matches();
    }
}
