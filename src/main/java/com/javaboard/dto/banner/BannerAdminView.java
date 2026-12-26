package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One banner in the banner list. {@code startsAt}/{@code endsAt} are shown in the service time zone;
 * {@code startsAtInput}/{@code endsAtInput} fill the edit form ({@code yyyy-MM-ddTHH:mm}). {@code status} is
 * LIVE, SCHEDULED, ENDED or OFF (inactive banner or group); {@code standing} says whether a LIVE one is really seen in each place.
 */
@Schema(description = "배너 관리 항목")
public record BannerAdminView(Long id, Long groupId, String groupName, String name, String type, String typeLabel, String imageFile, String imageUrl, String imageAlt, String linkUrl,
                              boolean openInNewWindow, String adsenseClient, String adsenseSlot, String device,
                              String deviceLabel, String startsAt, String endsAt, String startsAtInput,
                              String endsAtInput, int sortOrder, int share, boolean active, String status, BannerStanding standing) {

    /** Its address as the list says it: without {@code https://}. */
    public String linkText() {
        return linkUrl.replaceFirst("^https?://", "");
    }
}
