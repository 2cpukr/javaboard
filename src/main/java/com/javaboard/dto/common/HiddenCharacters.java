package com.javaboard.dto.common;

import java.util.Set;

/**
 * Characters that show nothing or change how the rest is shown: zero-width and direction marks, spaces other than the
 * ordinary one (full-width, no-break), control characters and blank letters such as the Hangul filler. Nicknames
 * refuse them ({@link NicknameLook}); text made only of them, or of spaces and line breaks, is empty
 * ({@link VisibleText}).
 */
public final class HiddenCharacters {

    /** Letters and symbols that show as blank: Hangul fillers, the blank Braille pattern, Khmer and Mongolian ones. */
    private static final Set<Integer> BLANK = Set.of(0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800, 0x17B4, 0x17B5, 0x180E);

    private HiddenCharacters() {
    }

    /** Whether the character shows nothing (the ordinary space shows as a gap and is not one of them). */
    public static boolean hidden(int codePoint) {
        return switch (Character.getType(codePoint)) {
            case Character.FORMAT, Character.CONTROL, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
                 Character.PRIVATE_USE, Character.SURROGATE, Character.UNASSIGNED -> true;
            case Character.SPACE_SEPARATOR -> codePoint != ' ';
            default -> BLANK.contains(codePoint);
        };
    }

    /** The text without them, trimmed and at most {@code max} characters. */
    public static String shown(String text, int max) {
        var shown = new StringBuilder();
        text.codePoints().filter(codePoint -> !hidden(codePoint)).limit(max).forEach(shown::appendCodePoint);
        return shown.toString().strip();
    }

    /** Whether nothing of the text shows: null, empty, or only spaces, line breaks and hidden characters. */
    public static boolean showsNothing(CharSequence text) {
        return text == null || text.codePoints().allMatch(codePoint -> codePoint == ' ' || hidden(codePoint));
    }
}
