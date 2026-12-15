package com.javaboard.security;

import java.util.Arrays;
import java.util.Optional;

/**
 * The member's pages that open only after they confirm who they are once more ({@link ReauthSession}): the page with
 * the forms that change the account and the withdrawal page. Each shows the confirmation in its place until then, and
 * the confirmation comes back to it (also after the round trip of an SNS sign-in).
 */
public enum ReauthTarget {
    EDIT("/my/profile/edit"),
    WITHDRAW("/my/withdraw");

    private final String path;

    ReauthTarget(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    /** The target a form names ({@code edit}, {@code withdraw}); anything else is the edit page. */
    public static ReauthTarget of(String name) {
        return find(name).orElse(EDIT);
    }

    static Optional<ReauthTarget> find(String name) {
        return Arrays.stream(values()).filter(target -> target.name().equalsIgnoreCase(name)).findFirst();
    }

    /** The form value for {@link #of}. */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
