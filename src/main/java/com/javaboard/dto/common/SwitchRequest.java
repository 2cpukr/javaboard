package com.javaboard.dto.common;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** An on/off switch of an admin list, saved as soon as it is pressed. */
@Schema(description = "켜고 끄기 요청")
public record SwitchRequest(
        @NotNull(message = "켤지 끌지 고르세요.")
        @Schema(description = "false면 사이트와 앱에 나오지 않음", example = "false")
        Boolean on
) {
}
