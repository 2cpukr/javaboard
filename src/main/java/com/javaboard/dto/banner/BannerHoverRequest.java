package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "배너 위치의 마우스 효과 변경 요청")
public record BannerHoverRequest(
        @NotBlank(message = "효과를 고르세요.")
        @Schema(description = "none, lift(떠오르기), zoom(그림 커지기), edge(테두리 색)", example = "lift")
        String hover
) {
}
