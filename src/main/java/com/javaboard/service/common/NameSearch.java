package com.javaboard.service.common;

import java.util.Locale;

/** Finds items of a short list already read (banners, popups) by part of their name, ignoring case. */
public final class NameSearch {

    private NameSearch() {
    }

    /** The text to look for, trimmed; null when there is none. */
    public static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Whether {@code name} contains {@code text}; every name does when it is null. */
    public static boolean matches(String name, String text) {
        return text == null || name.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT));
    }
}
