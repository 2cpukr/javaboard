package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "애드센스가 막힌 자리의 부탁 문구")
public record BlockedAdNoticeRequest(
        @NotNull(message = "부탁 문구를 보내세요.")
        @Schema(description = "부탁 한 줄, 비우면 보이지 않음", example = "이 사이트는 광고로 운영됩니다. 광고 차단기에서 이 사이트를 허용해 주세요.")
        String text
) {
}
