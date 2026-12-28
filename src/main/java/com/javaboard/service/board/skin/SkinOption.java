package com.javaboard.service.board.skin;

/**
 * A setting a board skin keeps per board ({@code boards.skin_options}), declared by the skin
 * ({@link BoardSkin#options()}): administrators set it in the board's 스킨 설정 dialog and the skin reads it with
 * {@link SkinOptionValues}. A whole number from {@code min} to {@code max}; a board that never set it has
 * {@code defaultValue}.
 *
 * @param name   the key, lower camel case
 * @param nobody for a member group ({@link #group}), what the list says for none picked; {@code null} for a number
 * @param note   what the administrator should know, in small letters under the field; {@code null} for none
 */
public record SkinOption(String name, String label, long min, long max, long defaultValue,
                         String nobody, String note) {

    public SkinOption {
        if (name == null || !name.matches("[a-z][a-zA-Z0-9]{0,29}")) {
            throw new IllegalArgumentException("A skin option name is lower camel case: " + name);
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("A skin option needs a label: " + name);
        }
        if (min > max || defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException("Bad limits for skin option " + name);
        }
    }

    /** A whole number from {@code min} to {@code max}, {@code defaultValue} until set. */
    public static SkinOption number(String name, String label, long min, long max, long defaultValue) {
        return new SkinOption(name, label, min, max, defaultValue, null, null);
    }

    /**
     * A member group picked from a list, kept by id, 0 ({@code nobody} in the list) until picked. A group that a board
     * names cannot be deleted ({@link SkinOptionsService}).
     */
    public static SkinOption group(String name, String label, String nobody, String note) {
        return new SkinOption(name, label, 0, Long.MAX_VALUE, 0, nobody, note);
    }

    public boolean isGroup() {
        return nobody != null;
    }

    /** Whether {@code value} is allowed. */
    public boolean allows(long value) {
        return value >= min && value <= max;
    }
}
