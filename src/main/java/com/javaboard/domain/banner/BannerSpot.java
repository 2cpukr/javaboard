package com.javaboard.domain.banner;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A place on one kind of screen, where a banner group shows or not whatever it does on the others. Written as
 * {@code HOME_TOP:PC}; {@code HOME_TOP} alone ({@code screen} is {@code null}) is the place on every screen that has it.
 */
@Embeddable
public record BannerSpot(
        @Enumerated(EnumType.STRING) @Column(name = "slot", nullable = false, length = 30) BannerSlot slot,
        @Enumerated(EnumType.STRING) @Column(name = "screen", nullable = false, length = 10) BannerScreen screen)
        implements Comparable<BannerSpot> {

    private static final Comparator<BannerSpot> ORDER = Comparator.comparing(BannerSpot::slot).thenComparing(BannerSpot::screen);

    /** Reads what {@link #toString()} wrote; IllegalArgumentException for anything else, also a screen without the place. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static BannerSpot valueOf(String text) {
        int colon = text.indexOf(':');
        if (colon < 0) {
            return new BannerSpot(BannerSlot.valueOf(text), null);
        }
        var spot = new BannerSpot(BannerSlot.valueOf(text.substring(0, colon)), BannerScreen.valueOf(text.substring(colon + 1)));
        if (!spot.slot.on(spot.screen)) {
            throw new IllegalArgumentException(text);
        }
        return spot;
    }

    /** Every screen that has the place. */
    public static List<BannerSpot> everywhere(BannerSlot slot) {
        return slot.screens().stream().map(screen -> new BannerSpot(slot, screen)).toList();
    }

    /** These with a place named alone written out for each of its screens, in order. */
    public static List<BannerSpot> each(Collection<BannerSpot> spots) {
        return spots.stream().flatMap(spot -> (spot.screen == null ? everywhere(spot.slot) : List.of(spot)).stream())
                .distinct().sorted().toList();
    }

    /** These in words, each place once with its screens: {@code 첫 화면 맨 위(PC 웹·모바일웹), 사이드바 하단(PC 웹)}. */
    public static String labels(Collection<BannerSpot> spots) {
        return each(spots).stream().collect(Collectors.groupingBy(BannerSpot::slot, () -> new EnumMap<>(BannerSlot.class),
                        Collectors.mapping(BannerSpot::screen, Collectors.toList())))
                .entrySet().stream().map(place -> place.getKey().label() + "(" + BannerScreen.labels(place.getValue()) + ")")
                .collect(Collectors.joining(", "));
    }

    @Override
    public int compareTo(BannerSpot other) {
        return ORDER.compare(this, other);
    }

    @JsonValue
    @Override
    public String toString() {
        return screen == null ? slot.name() : slot + ":" + screen;
    }
}
