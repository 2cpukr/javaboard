package com.javaboard.domain.banner;

import java.util.Comparator;

/**
 * A banner in one of its group's places, which count apart in the statistics. Pages, the app and the addresses of
 * clicks write it as {@code 12-HOME_TOP}; {@code slot} is {@code null} when only the banner is told ({@code 12}).
 */
public record BannerPlace(Long bannerId, BannerSlot slot) implements Comparable<BannerPlace> {

    private static final Comparator<BannerPlace> ORDER = Comparator.comparing(BannerPlace::bannerId)
            .thenComparing(BannerPlace::slot, Comparator.nullsFirst(Comparator.naturalOrder()));

    /** Reads what {@link #toString()} wrote (Spring reads request values with it); IllegalArgumentException for anything else. */
    public static BannerPlace valueOf(String text) {
        int dash = text.indexOf('-');
        return dash < 0 ? new BannerPlace(Long.valueOf(text), null)
                : new BannerPlace(Long.valueOf(text.substring(0, dash)), BannerSlot.valueOf(text.substring(dash + 1)));
    }

    @Override
    public int compareTo(BannerPlace other) {
        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {
        return slot == null ? String.valueOf(bannerId) : bannerId + "-" + slot;
    }
}
