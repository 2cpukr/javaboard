package com.javaboard.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** The random {@code state} of a trip to another site's sign-in and back, so only the browser that left can finish it. */
public final class OAuthState {

    private static final SecureRandom RANDOM = new SecureRandom();

    private OAuthState() {
    }

    public static String create() {
        var bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Whether what came back is the one that left. */
    public static boolean matches(String left, String back) {
        return left != null && back != null
                && MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), back.getBytes(StandardCharsets.UTF_8));
    }
}
