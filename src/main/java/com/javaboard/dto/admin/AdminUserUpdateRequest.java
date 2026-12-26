package com.javaboard.dto.admin;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.ChangedEmailField;
import com.javaboard.dto.common.NewPasswordField;
import com.javaboard.dto.common.NicknameField;
import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "관리자 계정 수정 요청. 아이디와 역할은 바꿀 수 없습니다.")
public record AdminUserUpdateRequest(
        @NicknameField
        @Schema(description = "사이트에서 글과 댓글에 보이는 이름. 아이디와 달라야 합니다.", example = "운영팀장")
        String nickname,
        @ChangedEmailField
        @Schema(description = "이메일. 앞뒤 공백을 제거하고 소문자로 변환합니다. 이메일이 없는 계정만 비울 수 있습니다.", example = "manager01@example.com")
        String email,
        @NewPasswordField
        @Schema(description = "새 비밀번호. 비우거나 생략하면 기존 비밀번호를 유지합니다.", example = "N3w!password",
                accessMode = Schema.AccessMode.WRITE_ONLY, nullable = true)
        String password,
        @Schema(description = "관리자 OTP 필수가 켜져 있어도 OTP 없이 로그인(최고 관리자는 안 됨). 생략하면 그대로", nullable = true)
        Boolean otpExempt
) {
    public AdminUserUpdateRequest {
        nickname = AccountRules.normalizeNickname(nickname);
        email = AccountRules.normalizeEmail(email);
        password = AccountRules.emptyToNull(password);
    }

    /** Never expose the password in logs or exception messages. */
    @Override
    public String toString() {
        return "AdminUserUpdateRequest[email=" + email + ", passwordChanged=" + (password != null) + "]";
    }
}
