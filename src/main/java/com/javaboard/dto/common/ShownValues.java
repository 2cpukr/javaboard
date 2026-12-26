package com.javaboard.dto.common;

import com.javaboard.domain.common.Sha256;

import java.util.Arrays;

/**
 * What a form page showed, as a mark it sends back in a hidden box ({@code shown}). When the stored values have another
 * mark by then, they were changed since the page was opened (another tab, someone else) and saving the form would put the
 * older ones back. The admin screens look for themselves instead ({@code adminApi.requireSame}, admin/common-ui/api.js).
 */
public final class ShownValues {

    private ShownValues() {
    }

    /** The mark of the values a form shows, in a fixed order. */
    public static String mark(Object... values) {
        return Sha256.hex(Arrays.deepToString(values));
    }

    /** Whether the values changed since they were shown; a form sent without the mark (the app) is taken as it is. */
    public static boolean changed(String shown, String now) {
        return shown != null && !shown.isBlank() && !shown.equals(now);
    }
}
