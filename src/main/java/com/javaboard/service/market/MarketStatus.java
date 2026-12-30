package com.javaboard.service.market;

import java.util.Arrays;

/**
 * A 중고장터 post's trade status, kept in its {@code extra_1} column by name ({@code null}: {@link #SELLING}).
 * {@link #HOLD} pauses the trade and can be undone; {@link #SOLD} and {@link #UNSOLD} close it until it is put back on sale.
 * {@link #RELISTED} is a post closed by putting it up again while it was open ({@link MarketRelisting}), never picked.
 */
public enum MarketStatus {
    SELLING("판매중", null), HOLD("보류", "보"), SOLD("완료", "완"), UNSOLD("미판매", "미"), RELISTED("다시 올림", "재");

    private final String label;
    private final String letter;

    MarketStatus(String label, String letter) {
        this.label = label;
        this.letter = letter;
    }

    public String label() {
        return label;
    }

    /** Its letter in the small square before a title in the list; {@code null} on sale. */
    public String letter() {
        return letter;
    }

    public boolean closed() {
        return this == SOLD || this == UNSOLD || this == RELISTED;
    }

    /** The status a stored value names; anything else is {@link #SELLING}. */
    public static MarketStatus of(Object stored) {
        return Arrays.stream(values()).filter(status -> status.name().equals(stored)).findFirst().orElse(SELLING);
    }

    /** Whether a closed trade may go back on sale (one put up again as another post does not). */
    public boolean reopens() {
        return this == SOLD || this == UNSOLD;
    }

    /** Where a trade may go from here: on sale or held it may close or switch, closed only back on sale. */
    public boolean canBecome(MarketStatus next) {
        return closed() ? reopens() && next == SELLING : next != this && next != RELISTED;
    }
}
