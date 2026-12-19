package com.javaboard.dto.admin;

import com.javaboard.dto.common.AccountRules;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;


@Schema(description = "관리자 계정 수정 요청. 아이디와 역할은 바꿀 수 없습니다.")
public record AdminUserUpdateRequest(
        @NotBlank @Email(message = AccountRules.EMAIL_MESSAGE) @Size(max = 120)
        @Schema(description = "이메일. 앞뒤 공백을 제거하고 소문자로 변환합니다.", example = "manager01@example.com")
        String email,
        @Pattern(regexp = AccountRules.PASSWORD_PATTERN, message = AccountRules.PASSWORD_MESSAGE)
        @Schema(description = "새 비밀번호. 비우거나 생략하면 기존 비밀번호를 유지합니다.", example = "N3w!password",
                accessMode = Schema.AccessMode.WRITE_ONLY, nullable = true)
        String password,
        @Schema(description = "관리자 OTP 필수가 켜져 있어도 OTP 없이 로그인(슈퍼 관리자는 안 됨). 생략하면 그대로", nullable = true)
        Boolean otpExempt
) {
    public AdminUserUpdateRequest {
        email = AccountRules.normalizeEmail(email);
        password = AccountRules.emptyToNull(password);
    }

    /** Never expose the password in logs or exception messages. */
    @Override
    public String toString() {
        return "AdminUserUpdateRequest[email=" + email + ", passwordChanged=" + (password != null) + "]";
    }
}
