package com.javaboard.dto.policy;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "선택 동의 항목 사용 여부 변경 요청")
public record PolicyEnabledRequest(
        @NotNull(message = "사용 여부를 보내세요.")
        @Schema(description = "회원 가입·내 정보에서 이 선택 동의를 받을지", example = "true")
        Boolean enabled
) {
}
