package com.javaboard.dto.common;

/**
 * Text that shows as something else than it is: characters that turn the order of the letters after them around (a file
 * "….exe" that reads as a document, a command that is copied differently from what was read) and marks piled on one
 * letter until they cover the lines around it. {@link PlainText} refuses it; where text is kept as it can be, such as
 * file names, {@link #without} leaves those characters out.
 */
public final class MisleadingText {

    /** Far above what any writing puts on one letter (accents, Thai tones, emoji: one to four). */
    static final int MAX_MARKS = 8;

    private static final String REVERSED = "글자 순서를 뒤집는 보이지 않는 문자는 넣을 수 없습니다.";
    private static final String PILED = "글자 하나에 겹쳐 쓰는 기호는 " + MAX_MARKS + "개까지 넣을 수 있습니다.";

    private MisleadingText() {
    }

    /** Why the text is not taken, as shown to who sent it; {@code null} when it is fine. */
    public static String refusal(CharSequence text) {
        if (text.codePoints().anyMatch(MisleadingText::reverses)) {
            return REVERSED;
        }
        var marks = new Marks();
        return text.codePoints().allMatch(marks::fits) ? null : PILED;
    }

    /** The text without the characters it would be refused for. */
    public static String without(String text) {
        var marks = new Marks();
        var kept = new StringBuilder(text.length());
        text.codePoints().filter(codePoint -> !reverses(codePoint) && marks.fits(codePoint)).forEach(kept::appendCodePoint);
        return kept.toString();
    }

    /**
     * The right-to-left embedding, override and isolate. Their left-to-right counterparts change nothing in Korean or
     * English and come along when a path is copied from a Windows dialog, so they are left alone, as are Arabic and
     * Hebrew letters, which run their own way without any of these.
     */
    private static boolean reverses(int codePoint) {
        return codePoint == 0x202B || codePoint == 0x202E || codePoint == 0x2067;
    }

    /** Counts the marks on the letter being read; invisible joiners between them do not start a new one. */
    private static final class Marks {
        private int count;

        boolean fits(int codePoint) {
            switch (Character.getType(codePoint)) {
                case Character.NON_SPACING_MARK, Character.ENCLOSING_MARK -> count++;
                case Character.FORMAT -> { }
                default -> count = 0;
            }
            return count <= MAX_MARKS;
        }
    }
}
