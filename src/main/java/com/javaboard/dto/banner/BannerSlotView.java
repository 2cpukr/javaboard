package com.javaboard.dto.banner;

import java.util.List;

/**
 * One place on the site where banners can show, with the banner groups put there: how many banners each has and how
 * many of those are showing now ({@code live}; none while the slot is switched off, {@code on}), whether phones and the
 * app have the place, whether its banners take turns or the first one stays ({@code turns}), and its mouse effect ({@code hover}, a {@code BannerHover} id).
 * {@code sold} is what to say of the banners paid for there before it is switched off; {@code null} for none.
 */
public record BannerSlotView(String slot, String label, String where, boolean onPhones, boolean inApp,
                             boolean on, boolean turns, String hover, List<Group> groups, long live, String sold) {

    /**
     * A banner group in the slot, on the screens {@code only} names ({@code null}: on all it has); {@code placed} is false
     * for one of the home columns without a place there.
     */
    public record Group(Long id, String code, String name, boolean active, String only, boolean placed, long live, long total) {
    }
}
