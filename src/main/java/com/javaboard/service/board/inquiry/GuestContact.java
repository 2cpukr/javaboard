package com.javaboard.service.board.inquiry;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A contact as it is compared, however the visitor wrote it: a phone number by its digits (010-1234-5678, 01012345678,
 * 010 1234 5678) and an email in lower case. What they sent is kept as they wrote it.
 */
record GuestContact(String value, boolean phone) {

    private static final Pattern PHONE = Pattern.compile("0\\d{8,10}");

    static GuestContact of(String typed) {
        var text = typed == null ? "" : typed.strip();
        var digits = text.replaceAll("[\\s-]", "");
        return PHONE.matcher(digits).matches() ? new GuestContact(digits, true)
                : new GuestContact(text.toLowerCase(Locale.ROOT), false);
    }

    boolean isEmpty() {
        return value.isEmpty();
    }
}
