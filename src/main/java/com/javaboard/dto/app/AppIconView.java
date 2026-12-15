package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** The member's own nickname icon in the app, with the limits the member page shows next to its upload box. */
@Schema(description = "내 닉네임 아이콘")
public record AppIconView(
        @Schema(description = "아이콘 주소(/level-icons/...png, 2배 크기 PNG), 없으면 null") String iconUrl,
        @Schema(description = "보이는 높이(논리 픽셀, 사이트 설정 member.icon_height)", example = "20") int height,
        @Schema(description = "보이는 최대 너비(논리 픽셀, member.icon_max_width)", example = "80") int maxWidth,
        @Schema(description = "올릴 파일 최대 크기(KB, member.icon_max_kb)", example = "50") int maxKb) {
}
