package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Linking the waiting SNS account to the account with the same email, whose password proves it is the same person. */
@Schema(description = "같은 이메일 계정에 SNS를 연동하고 로그인하는 요청")
public record AppSocialLinkRequest(
        @Schema(description = "앱 주소로 받은 signup") @NotBlank(message = "가입 정보가 없습니다.") @Size(max = 100) String ticket,
        @Schema(description = "시작할 때 보낸 challenge의 원래 값") @NotBlank(message = "확인 값이 없습니다.") @Size(max = 128) String verifier,
        @Schema(description = "그 계정의 비밀번호") @NotBlank(message = "비밀번호를 입력하세요.") @Size(max = 200) String password,
        @Schema(description = "기기 이름(선택)") @Size(max = 100) String deviceName) {

    /** Never the password, the ticket or its verifier in logs or exception messages. */
    @Override
    public String toString() {
        return "AppSocialLinkRequest[]";
    }
}
