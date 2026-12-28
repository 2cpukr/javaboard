package com.javaboard.service.board.skin;

import com.javaboard.domain.board.ExtraColumn;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * A value a board skin keeps for each post (a market price, a job's closing date), stored in one of the post's spare
 * columns ({@link ExtraColumn}) and declared by the skin ({@link BoardSkin#fields()}): shown on the post form under
 * {@code label} and on the post page, checked by the server ({@link SkinFields}).
 *
 * @param name      the form key ({@code extras[name]}), lower camel case
 * @param column    where it is stored: a text column for {@link #text}, a number column for {@link #number}, the date
 *                  column for {@link #date}
 * @param maxLength the longest text (1–255)
 * @param choices   the only texts allowed, offered as a list; empty for free text
 * @param min       the smallest number allowed
 * @param max       the largest number allowed
 * @param pattern   a regular expression a text must match whole, or {@code null}
 * @param example   how a matching text looks, for the refusal (e.g. "010-1234-5678 또는 name@example.com")
 * @param mask      how others than the author see a personal value ({@link #personal}), or {@code null} for a value all
 *                  readers of the post see
 * @param note      what the writer should know, in small letters beside the field (its lines run on; on a phone each is its own);
 *                  the field is then a narrow box with its label in it ({@link #explained}); {@code null} for none
 * @param unit      what a number counts, right after its box on a phone ({@link #counted}); {@code null} for none
 */
public record SkinField(String name, String label, ExtraColumn column, boolean required, int maxLength,
                        List<String> choices, long min, long max, String pattern, String example,
                        UnaryOperator<String> mask, String note, String unit) {

    public static final int DEFAULT_MAX_LENGTH = 100;

    public SkinField {
        if (name == null || !name.matches("[a-z][a-zA-Z0-9]{0,29}")) {
            throw new IllegalArgumentException("A skin field name is lower camel case: " + name);
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("A skin field needs a label: " + name);
        }
        if (maxLength < 1 || maxLength > ExtraColumn.MAX_TEXT_LENGTH || min > max) {
            throw new IllegalArgumentException("Bad limits for skin field " + name);
        }
        choices = List.copyOf(choices);
    }

    /** Free text, at most {@value #DEFAULT_MAX_LENGTH} characters, kept in a text column. */
    public static SkinField text(String name, String label, ExtraColumn column) {
        return new SkinField(name, label, of(column, ExtraColumn.Kind.TEXT), false, DEFAULT_MAX_LENGTH, List.of(), 0, 0, null, null, null, null, null);
    }

    /** A whole number, 0 or more, kept in a number column. */
    public static SkinField number(String name, String label, ExtraColumn column) {
        return new SkinField(name, label, of(column, ExtraColumn.Kind.NUMBER), false, DEFAULT_MAX_LENGTH, List.of(),
                0, Long.MAX_VALUE, null, null, null, null, null);
    }

    /** A date (yyyy-MM-dd), kept in the date column. */
    public static SkinField date(String name, String label, ExtraColumn column) {
        return new SkinField(name, label, of(column, ExtraColumn.Kind.DATE), false, DEFAULT_MAX_LENGTH, List.of(), 0, 0, null, null, null, null, null);
    }

    /** Must be filled in. */
    public SkinField mandatory() {
        return new SkinField(name, label, column, true, maxLength, choices, min, max, pattern, example, mask, note, unit);
    }

    public SkinField maxLength(int length) {
        return new SkinField(name, label, column, required, length, choices, min, max, pattern, example, mask, note, unit);
    }

    /** Only these texts (a list to pick from). */
    public SkinField choices(String... allowed) {
        return new SkinField(name, label, column, required, maxLength, List.of(allowed), min, max, pattern, example, mask, note, unit);
    }

    /** A text matching {@code regex} whole; refused with {@code looksLike} as the example. */
    public SkinField matching(String regex, String looksLike) {
        return new SkinField(name, label, column, required, maxLength, choices, min, max, regex, looksLike, mask, note, unit);
    }

    /**
     * Someone's personal information: everyone but the post's author sees it through {@code hidden} ({@link SkinFields}),
     * also in what the server sends.
     */
    public SkinField personal(UnaryOperator<String> hidden) {
        return new SkinField(name, label, column, required, maxLength, choices, min, max, pattern, example, hidden, note, unit);
    }

    /** Numbers from {@code smallest} to {@code largest}. */
    public SkinField range(long smallest, long largest) {
        return new SkinField(name, label, column, required, maxLength, choices, smallest, largest, pattern, example, mask, note, unit);
    }

    /** On the post form it is a narrow box with its label in it and {@code note} beside it; on a phone the note opens by a question mark. */
    public SkinField explained(String note) {
        return new SkinField(name, label, column, required, maxLength, choices, min, max, pattern, example, mask, note, unit);
    }

    /** A number of these ("P"), said right after its box on a phone. */
    public SkinField counted(String unit) {
        return new SkinField(name, label, column, required, maxLength, choices, min, max, pattern, example, mask, note, unit);
    }

    /** The first line of its list of {@link #choices}, before one is picked. */
    public String prompt() {
        return "선택";
    }

    public ExtraColumn.Kind kind() {
        return column.kind();
    }

    private static ExtraColumn of(ExtraColumn column, ExtraColumn.Kind kind) {
        if (column == null || column.kind() != kind) {
            throw new IllegalArgumentException("A " + kind + " field needs a " + kind + " column, not " + column);
        }
        return column;
    }
}
