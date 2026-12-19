package com.javaboard.dto.admin;

import com.javaboard.dto.common.AccountRules;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "회원을 관리자로 지정하는 요청. 지정된 관리자는 ADMIN 역할이고 회원으로도 그대로 활동합니다.")
public record AdminUserAppointRequest(
        @NotBlank(message = "회원 아이디를 입력하세요.")
        @Schema(description = "지정할 회원의 로그인 아이디", example = "member01")
        String username,
        @Schema(description = "관리자 OTP 필수가 켜져 있어도 OTP 없이 로그인", example = "true")
        Boolean otpExempt
) {
    public AdminUserAppointRequest {
        otpExempt = Boolean.TRUE.equals(otpExempt);
        username = AccountRules.normalizeUsername(username);
    }
}
