package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Asking what an SNS sign-in without a member needs, with the ticket the app's browser came back with. */
@Schema(description = "SNS 가입 화면 요청")
public record AppSocialSignupRequest(
        @Schema(description = "앱 주소로 받은 signup") @NotBlank(message = "가입 정보가 없습니다.") @Size(max = 100) String ticket,
        @Schema(description = "시작할 때 보낸 challenge의 원래 값(PKCE code_verifier, 43~128자)")
        @NotBlank(message = "확인 값이 없습니다.") @Size(max = 128) String verifier) {
}
