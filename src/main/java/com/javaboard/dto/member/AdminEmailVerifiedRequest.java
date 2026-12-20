package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "관리자가 바꾸는 회원의 이메일 인증 상태")
public record AdminEmailVerifiedRequest(
        @Schema(description = "인증됨이면 true", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Boolean verified) {
}
