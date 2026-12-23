package com.javaboard.dto.admin;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.EmailField;
import com.javaboard.dto.common.NicknameField;
import com.javaboard.dto.common.PasswordField;
import com.javaboard.dto.common.UsernameField;
import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "신규 관리자 계정 등록 요청. 새 계정은 ADMIN 역할로 만들어집니다.")
public record AdminUserCreateRequest(
        @UsernameField
        @Schema(description = "로그인 아이디. 앞뒤 공백을 제거하고 소문자로 변환합니다.", example = "manager01")
        String username,
        @PasswordField
        @Schema(description = "비밀번호. 저장 시 BCrypt로 암호화합니다.", example = "S3cure!pass", accessMode = Schema.AccessMode.WRITE_ONLY)
        String password,
        @NicknameField
        @Schema(description = "사이트에서 글과 댓글에 보이는 이름. 아이디와 달라야 합니다.", example = "운영팀장")
        String nickname,
        @EmailField
        @Schema(description = "이메일. 앞뒤 공백을 제거하고 소문자로 변환합니다.", example = "manager01@example.com")
        String email,
        @Schema(description = "관리자 OTP 필수가 켜져 있어도 OTP 없이 로그인", example = "false")
        Boolean otpExempt
) {
    public AdminUserCreateRequest {
        otpExempt = Boolean.TRUE.equals(otpExempt);
        username = AccountRules.normalizeUsername(username);
        nickname = AccountRules.normalizeNickname(nickname);
        email = AccountRules.normalizeEmail(email);
    }

    /** Never expose the password in logs or exception messages. */
    @Override
    public String toString() {
        return "AdminUserCreateRequest[username=" + username + ", email=" + email + "]";
    }
}
