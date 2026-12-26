package com.javaboard.dto.banner;

import com.javaboard.domain.banner.BannerSlot;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * One group in the banner group list; a group with banners cannot be deleted. {@code homePlaces} is in how many places
 * between the home page's boxes it is (0 for one that is to show there but has none yet).
 */
@Schema(description = "배너 그룹 관리 항목")
public record BannerGroupAdminView(Long id, String code, String name, String description, List<BannerSlot> slots,
                                   int sortOrder, boolean active, int homePlaces, long bannerCount, String createdAt) {

    public boolean showsIn(BannerSlot slot) {
        return slots.contains(slot);
    }

    /** The slots for the screens' scripts, e.g. {@code HOME_TOP,BOARD_TOP}. */
    public String slotNames() {
        return slots.stream().map(BannerSlot::name).collect(Collectors.joining(","));
    }

    /**
     * What an administrator changes about the group, in one short text that differs once any of it does: a form sends back
     * the one it was filled with ({@link BannerGroupRequest#revision()}), so it cannot put older values over newer ones.
     */
    @JsonProperty
    public String revision() {
        return Integer.toHexString(Arrays.asList(name, description, slotNames(), sortOrder, active).hashCode());
    }

    /** Where it shows in a few words: the first place and how many more. */
    public String where() {
        return BannerSlot.brief(slots);
    }
}
