package com.javaboard.dto.banner;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerSpot;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * One group in the banner group list; a group with banners cannot be deleted. {@code homePlaces} is in how many places
 * between the home page's boxes it is, by the screens it is to show there on (0 for one it has no place on yet).
 * {@code status} is a {@code ShowingStatus}, the period in words and as the form takes it; {@code replaces} the id of the group
 * it is a copy of and has not taken over from ({@code null}: none).
 */
@Schema(description = "배너 그룹 관리 항목")
public record BannerGroupAdminView(Long id, String code, String name, String description,
                                   @JsonProperty("slots") List<BannerSpot> spots,
                                   boolean active, String status, String startsAt, String endsAt,
                                   String startsAtInput, String endsAtInput, Long replaces, Map<BannerScreen, Integer> homePlaces, long bannerCount,
                                   String createdAt) {

    /** The slots it shows in, on any screen. */
    public List<BannerSlot> slots() {
        return spots.stream().map(BannerSpot::slot).distinct().toList();
    }

    /** Its places for the screens' scripts, e.g. {@code HOME_TOP:PC,HOME_TOP:PHONE,BOARD_TOP:APP}. */
    @JsonProperty
    public String places() {
        return spots.stream().map(BannerSpot::toString).collect(Collectors.joining(","));
    }

    /**
     * What an administrator changes about the group, in one short text that differs once any of it does: a form sends back
     * the one it was filled with ({@link BannerGroupRequest#revision()}), so it cannot put older values over newer ones.
     */
    @JsonProperty
    public String revision() {
        return Integer.toHexString(Arrays.asList(name, description, places(), active, startsAtInput, endsAtInput).hashCode());
    }

    /** Where it shows in a few words: the first place and how many more. */
    public String where() {
        return BannerSlot.brief(slots());
    }

    /** The screens it shows in the slot on, between the home page's boxes with how many places it has there: {@code PC 웹 2곳 · 모바일웹}. */
    public String screens(BannerSlot slot) {
        return spots.stream().filter(spot -> spot.slot() == slot).map(BannerSpot::screen)
                .map(screen -> screen.label() + (slot == BannerSlot.HOME_COLUMN ? places(screen) : ""))
                .collect(Collectors.joining(" · "));
    }

    /** The screens it shows in the slot on, when the slot is on others too; {@code null} when on all. */
    public String only(BannerSlot slot) {
        var screens = spots.stream().filter(spot -> spot.slot() == slot).map(BannerSpot::screen).toList();
        return screens.equals(slot.screens()) ? null : BannerScreen.labels(screens);
    }

    private String places(BannerScreen screen) {
        int count = homePlaces.get(screen);
        return count > 1 ? " " + count + "곳" : count == 0 && !unplaced() ? " 나올 곳 없음" : "";
    }

    /** Whether it is to show between the home page's boxes and has no place there on any screen. */
    public boolean unplaced() {
        return !homePlaces.isEmpty() && homePlaces.values().stream().allMatch(count -> count == 0);
    }

    /** The screens it has no place on yet between the home page's boxes, though it is to show there, for the banner form. */
    public String unplacedOn() {
        return homePlaces.entrySet().stream().filter(places -> places.getValue() == 0).map(places -> places.getKey().name())
                .collect(Collectors.joining(","));
    }
}
