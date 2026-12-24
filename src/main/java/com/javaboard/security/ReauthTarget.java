package com.javaboard.security;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Where the member confirms who they are once more ({@link ReauthSession}) and comes back to: a row of 내 정보 that is
 * changed in place ({@code ?edit=<key>} opens it), the page itself, or the withdrawal page.
 */
public enum ReauthTarget {
    INFO, USERNAME, NICKNAME, EMAIL, PASSWORD, ICON, BIO, SIGNATURE, SOCIAL,
    WITHDRAW {
        @Override
        public String path() {
            return "/my/withdraw";
        }
    };

    /** 내 정보, whose rows are changed in place. */
    public static final String PAGE = "/my/profile";
    /** The parameter naming the row, in the page's address and in the row's form. */
    public static final String ROW = "edit";

    public String path() {
        return this == INFO ? PAGE : PAGE + "?" + ROW + "=" + key();
    }

    /** The address with one more parameter ({@code name} or {@code name=value}). */
    public String path(String parameter) {
        var path = path();
        return path + (path.indexOf('?') < 0 ? "?" : "&") + parameter;
    }

    /** The target a form names; anything else is 내 정보 itself. */
    public static ReauthTarget of(String name) {
        return find(name).orElse(INFO);
    }

    public static Optional<ReauthTarget> find(String name) {
        return Arrays.stream(values()).filter(target -> target.name().equalsIgnoreCase(name)).findFirst();
    }

    /** The form value for {@link #of}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
