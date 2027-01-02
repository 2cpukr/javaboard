package com.javaboard.dto.logo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One logo in the logo list. {@code phoneImageFile}/{@code phoneImageUrl} are
 * {@code null} when a phone shows the same picture. {@code startsAt}/{@code endsAt} are shown in the service time zone;
 * {@code startsAtInput}/{@code endsAtInput} fill the edit form ({@code yyyy-MM-ddTHH:mm}). {@code status} is LIVE,
 * SCHEDULED, ENDED or OFF; {@code hidden} says why nobody sees a LIVE one ({@code null}: it is seen).
 */
@Schema(description = "로고 관리 항목")
public record SiteLogoAdminView(Long id, String name, String imageFile, String imageUrl,
                                String phoneImageFile, String phoneImageUrl, String startsAt, String endsAt,
                                String startsAtInput, String endsAtInput, boolean active, String status, String hidden) {
}
