package com.javaboard.domain.banner;

import java.util.Collection;
import java.util.stream.Collectors;

/** What a visitor sees the site on; a banner group is put in its places for each of them apart ({@link BannerSpot}). */
public enum BannerScreen {
    PC("PC 웹"),
    PHONE("모바일웹"),
    APP("앱");

    private final String label;

    BannerScreen(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** These in a few words: {@code PC 웹·모바일웹}. */
    public static String labels(Collection<BannerScreen> screens) {
        return screens.stream().map(BannerScreen::label).collect(Collectors.joining("·"));
    }
}
