package com.javaboard.dto.banner;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** A banner of a group as its preview draws it; {@code imageUrl} is {@code null} for an AdSense unit. */
@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(description = "배너 그룹 미리보기의 배너")
public record GroupBannerView(
        String name,
        @Schema(description = "이미지 주소. 애드센스 배너는 null") String imageUrl,
        @Schema(description = "PC 웹에 나오는지") boolean onPc,
        @Schema(description = "모바일웹에 나오는지") boolean onPhone,
        @Schema(description = "앱에 나오는지(애드센스는 앱에 없음)") boolean inApp,
        @Schema(description = "'광고' 표시가 붙는지") boolean paid) {
}
