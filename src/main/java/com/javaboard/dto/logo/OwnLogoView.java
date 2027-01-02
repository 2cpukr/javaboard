package com.javaboard.dto.logo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "기본 로고의 그림. 올린 것이 없으면 모두 null")
public record OwnLogoView(String imageFile, String imageUrl, String phoneImageFile, String phoneImageUrl) {
}
