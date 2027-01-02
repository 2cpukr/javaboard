package com.javaboard.dto.decoration;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "올린 장식 그림: 장식 저장 때 보낼 이름과 미리보기 주소")
public record SiteDecorationImageView(String imageFile, String url) {
}
