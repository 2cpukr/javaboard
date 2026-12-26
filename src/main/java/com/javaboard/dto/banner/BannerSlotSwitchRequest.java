package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "배너 위치 켜고 끄기 요청")
public record BannerSlotSwitchRequest(
        @NotNull(message = "켤지 끌지 고르세요.")
        @Schema(description = "false면 그 위치의 배너가 사이트와 앱에 나오지 않음", example = "false")
        Boolean on
) {
}
