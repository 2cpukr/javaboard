package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.stream.Collectors;

/**
 * One banner in the banner list. {@code startsAt}/{@code endsAt} are shown in the service time zone;
 * {@code startsAtInput}/{@code endsAtInput} fill the edit form ({@code yyyy-MM-ddTHH:mm}). {@code status} is
 * LIVE, SCHEDULED, ENDED or OFF (inactive banner, or no group of it that is active); {@code standing} says whether a LIVE one is really seen in each place.
 */
@Schema(description = "배너 관리 항목")
public record BannerAdminView(Long id, List<InGroup> groups, String name, String type, String typeLabel, String imageFile, String imageUrl, String imageAlt, String linkUrl,
                              boolean openInNewWindow, String adsenseClient, String adsenseSlot, String device,
                              String deviceLabel, String startsAt, String endsAt, String startsAtInput,
                              String endsAtInput, int sortOrder, int share, boolean active, String status, BannerStanding standing) {

    /**
     * One of its groups: where the group itself stands ({@code status}), and whether it is one the banner goes by now
     * ({@code main}): those that show, else the nearest to that. These come first.
     */
    public record InGroup(Long id, String name, String status, boolean main) {
    }

    /** The ids of its groups for the screens' scripts: {@code 1,4}. */
    public String groupIds() {
        return groups.stream().map(group -> group.id().toString()).collect(Collectors.joining(","));
    }

    /** Their names when there are several ({@code '메인', '설 행사'}), to be told before it is deleted from all of them; else {@code null}. */
    public String groupNames() {
        return groups.size() == 1 ? null : groups.stream().map(group -> "'" + group.name() + "'").collect(Collectors.joining(", "));
    }

    /** Its address as the list says it: without {@code https://}. */
    public String linkText() {
        return linkUrl.replaceFirst("^https?://", "");
    }
}
