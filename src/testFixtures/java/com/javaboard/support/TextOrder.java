package com.javaboard.support;

import org.assertj.core.api.ThrowingConsumer;

import java.util.Arrays;
import java.util.List;

/**
 * "These pieces appear in this order" for page HTML: {@code assertThat(html).satisfies(inOrder("<h1", "id=\"list\""))}.
 * It checks what AssertJ's {@code containsSubsequence} checks, but that copies the rest of the text for every piece
 * it looks for, which took 20 seconds and more on a large Korean admin page; this one only moves an index. Tests use
 * this instead ({@code TestHelperUsageTest}).
 */
public final class TextOrder {

    private TextOrder() {
    }

    public static ThrowingConsumer<CharSequence> inOrder(CharSequence... pieces) {
        return inOrder(Arrays.asList(pieces));
    }

    public static ThrowingConsumer<CharSequence> inOrder(List<? extends CharSequence> pieces) {
        return actual -> {
            if (actual == null) {
                throw new AssertionError("Expecting text with " + pieces + " in this order, but it was null");
            }
            var text = actual.toString();
            int from = 0;
            for (int i = 0; i < pieces.size(); i++) {
                var piece = pieces.get(i).toString();
                int found = text.indexOf(piece, from);
                if (found < 0) {
                    throw new AssertionError("Expecting " + pieces + " in this order, but piece " + (i + 1) + " \""
                            + piece + "\" is not found " + (i == 0 ? "in the text" : "after \"" + pieces.get(i - 1)
                            + "\" (position " + from + ")") + " of " + text.length() + " characters:\n" + text);
                }
                from = found + piece.length();
            }
        };
    }
}
