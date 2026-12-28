package com.javaboard.dto.board;

import java.util.List;

/**
 * A board's skin settings for the admin 스킨 설정 dialog: the skin and each setting it declares with its limits and
 * the board's value.
 */
public record SkinOptionsView(String skin, String skinLabel, List<Item> options) {

    /** @param choices the values to pick from, empty for a number typed in; {@code note} is {@code null} for none */
    public record Item(String name, String label, long min, long max, long value, List<Choice> choices, String note) {
    }

    public record Choice(long value, String label) {
    }
}
