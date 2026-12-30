package com.javaboard.dto.logo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "올린 로고 그림: 로고 저장 때 imageFile로 보낼 이름과 미리보기 주소")
public record SiteLogoImageView(String imageFile, String url) {
}
