package com.javaboard.dto.common;

import java.text.Normalizer;
import java.util.Locale;

/**
 * How a nickname looks, so nobody can pass for another member with a nickname that only reads the same:
 * {@link #hasHiddenCharacter} refuses characters that show nothing or change how the rest is shown (zero-width and
 * direction marks, spaces other than the ordinary one, blank letters such as the Hangul filler), and {@link #key} is
 * what two nicknames are compared by ({@code user_profiles.nickname_key}, unique): the same for upper and lower case,
 * full-width and ordinary letters, with or without spaces, accents or other marks added to a letter.
 * Letters of different scripts that merely resemble each other (Latin "a" and Cyrillic "а") stay different.
 */
public final class NicknameLook {

    public static final String HIDDEN_MESSAGE = "닉네임에 보이지 않는 글자나 특수 공백은 쓸 수 없습니다.";
    /** The size of {@code user_profiles.nickname_key}; a longer key (letters that spell out as many) is cut. */
    public static final int MAX_KEY_LENGTH = 255;


    private NicknameLook() {
    }

    /** Whether the nickname has a character that shows nothing, or nothing that shows at all. */
    public static boolean hasHiddenCharacter(String nickname) {
        return nickname == null || nickname.codePoints().anyMatch(HiddenCharacters::hidden) || key(nickname).isEmpty();
    }

    /** What nicknames are compared by; empty when nothing of the nickname shows. */
    public static String key(String nickname) {
        if (nickname == null) {
            return "";
        }
        var key = new StringBuilder(nickname.length());
        // Compatibility forms become ordinary letters (ａ → a); decomposing then lets added marks be dropped (é → e).
        Normalizer.normalize(Normalizer.normalize(nickname, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT),
                        Normalizer.Form.NFD).codePoints()
                .filter(codePoint -> !HiddenCharacters.hidden(codePoint) && !ignored(codePoint)).forEach(key::appendCodePoint);
        var composed = Normalizer.normalize(key, Normalizer.Form.NFC);
        return composed.length() > MAX_KEY_LENGTH
                ? composed.substring(0, composed.offsetByCodePoints(0, composed.codePointCount(0, MAX_KEY_LENGTH)))
                : composed;
    }


    /** Left out of the key though allowed in a nickname: spaces and marks added to a letter. */
    private static boolean ignored(int codePoint) {
        int type = Character.getType(codePoint);
        return codePoint == ' ' || type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK;
    }
}
