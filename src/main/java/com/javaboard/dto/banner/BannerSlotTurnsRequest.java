package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "배너 위치에 배너가 여러 개일 때 보이는 방법")
public record BannerSlotTurnsRequest(
        @NotNull(message = "번갈아 보일지 고르세요.")
        @Schema(description = "true면 노출 비율대로 번갈아 하나씩, false면 맨 앞 하나만", example = "true")
        Boolean turns
) {
}
