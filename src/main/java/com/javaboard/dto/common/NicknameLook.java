package com.javaboard.dto.common;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/**
 * How a nickname looks, so nobody can pass for another member with a nickname that only reads the same:
 * {@link #hasHiddenCharacter} refuses characters that show nothing or change how the rest is shown (zero-width and
 * direction marks, spaces other than the ordinary one, blank letters such as the Hangul filler), and {@link #key} is
 * what two nicknames are compared by ({@code user_profiles.nickname_key}, unique): the same for upper and lower case,
 * full-width and ordinary letters, with or without spaces, accents or other marks added to a letter.
 * {@link #problem} also refuses a comma and spaces side by side.
 * Letters of different scripts that merely resemble each other (Latin "a" and Cyrillic "а") stay different.
 */
public final class NicknameLook {

    public static final String HIDDEN_MESSAGE = "닉네임에 보이지 않는 글자나 특수 공백은 쓸 수 없습니다.";
    /** The comma and what reads as one: the names a message goes to are written with commas between them. */
    public static final String COMMAS = ",\uFF0C\uFE50\uFE10\u201A";
    public static final String COMMA_MESSAGE = "닉네임에 쉼표(,)는 쓸 수 없습니다.";
    /** Two spaces are shown as one: whoever types the name as it reads would not find the member. */
    public static final String SPACES_MESSAGE = "닉네임에 띄어쓰기를 두 칸 이상 이어서 쓸 수 없습니다.";
    /** The size of {@code user_profiles.nickname_key}; a longer key (letters that spell out as many) is cut. */
    public static final int MAX_KEY_LENGTH = 255;


    private NicknameLook() {
    }

    /** What is wrong with the characters of a nickname being chosen, if anything; one from before stays until changed. */
    public static Optional<String> problem(String nickname) {
        if (hasHiddenCharacter(nickname)) {
            return Optional.of(HIDDEN_MESSAGE);
        }
        if (nickname.chars().anyMatch(character -> COMMAS.indexOf(character) >= 0)) {
            return Optional.of(COMMA_MESSAGE);
        }
        return nickname.contains("  ") ? Optional.of(SPACES_MESSAGE) : Optional.empty();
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
