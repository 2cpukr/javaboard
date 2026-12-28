package com.javaboard.dto.minigame;

/**
 * One of the twenty cards of 섯다: numbers 0 and 1 are January's two, 18 and 19 October's. The first card of January,
 * March and August is that month's 광. Its picture is {@code #c<number>} of {@code site-ui/hwatu.svg}.
 */
public record SutdaCard(int number) implements java.io.Serializable {

    public static final int COUNT = 20;

    public int month() {
        return number / 2 + 1;
    }

    public boolean gwang() {
        return number % 2 == 0 && (month() == 1 || month() == 3 || month() == 8);
    }

    /** Its name for a screen reader: "3월 광", "10월". */
    public String label() {
        return month() + "월" + (gwang() ? " 광" : "");
    }
}
