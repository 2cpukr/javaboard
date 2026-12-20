package com.javaboard.service.market;

import java.util.Arrays;

/**
 * A 중고장터 post's trade status, kept in its {@code extra_1} column by name ({@code null}: {@link #SELLING}).
 * {@link #HOLD} pauses the trade and can be undone; {@link #SOLD} and {@link #UNSOLD} close it for good.
 */
public enum MarketStatus {
    SELLING("판매중"), HOLD("보류"), SOLD("완료"), UNSOLD("미판매");

    private final String label;

    MarketStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean closed() {
        return this == SOLD || this == UNSOLD;
    }

    /** The status a stored value names; anything else is {@link #SELLING}. */
    public static MarketStatus of(Object stored) {
        return Arrays.stream(values()).filter(status -> status.name().equals(stored)).findFirst().orElse(SELLING);
    }

    /** Where a trade may go from here: on sale or held it may close or switch, closed it stays. */
    public boolean canBecome(MarketStatus next) {
        return !closed() && next != this;
    }
}
