package com.javaboard.domain.banner;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * What the image banners of a slot do while the mouse is on them (or the keyboard focus). Only banners with a link
 * move, so one that cannot be clicked does not look as if it could; the looks are in
 * {@code src/main/tailwind/slot-hover.css}.
 */
public enum BannerHover {
    NONE("없음"),
    LIFT("떠오르기"),
    ZOOM("그림 커지기"),
    EDGE("테두리 색");

    private final String label;

    BannerHover(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** The stored form, also the {@code data-hover} value the stylesheet reads. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<BannerHover> of(String id) {
        return Arrays.stream(values()).filter(hover -> hover.id().equals(id)).findFirst();
    }
}
