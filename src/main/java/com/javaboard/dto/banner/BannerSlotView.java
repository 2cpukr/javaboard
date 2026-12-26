package com.javaboard.dto.banner;

import java.util.List;

/**
 * One place on the site where banners can show, with the banner groups put there: how many banners each has and how
 * many of those are showing now ({@code live}; none while the slot is switched off, {@code on}), whether phones and the
 * app have the place, and its mouse effect ({@code hover}, a {@code BannerHover} id).
 */
public record BannerSlotView(String slot, String label, String where, boolean onPhones, boolean inApp,
                             boolean on, String hover, List<Group> groups, long live) {

    /** A banner group in the slot. */
    public record Group(Long id, String code, String name, boolean active, long live, long total) {
    }
}
