package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;

/** One group in the banner group list; a group with banners cannot be deleted. {@code placed} is false when it has no place on the home page yet. */
@Schema(description = "배너 그룹 관리 항목")
public record BannerGroupAdminView(Long id, String code, String name, String description, String slot, String slotLabel,
                                   int sortOrder, boolean active, boolean placed, long bannerCount, String createdAt) {
}
