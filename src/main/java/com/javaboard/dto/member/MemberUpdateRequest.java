package com.javaboard.dto.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.ChangedEmailField;
import com.javaboard.dto.common.NewPasswordField;
import com.javaboard.dto.common.NicknameField;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "회원 정보 수정 요청(아이디는 바꿀 수 없음)")
public record MemberUpdateRequest(
        @NicknameField
        @Schema(description = "닉네임. 앞뒤 공백을 제거합니다.", example = "회원01")
        String nickname,
        @ChangedEmailField
        @Schema(description = "이메일. 앞뒤 공백을 제거하고 소문자로 변환합니다. 이메일이 없는 계정만 비울 수 있습니다. 바꾸면 미인증 상태가 됩니다.", example = "member01@example.com")
        String email,
        @NewPasswordField
        @Schema(description = "새 비밀번호. 비우면 그대로 둡니다. 바꾸면 회원의 다른 로그인은 끝납니다.", example = "N3w!pass",
                accessMode = Schema.AccessMode.WRITE_ONLY)
        String password,
        @Schema(description = "창을 열 때의 닉네임. 주면 바꾼 칸만 저장하고, 그사이 다른 관리자가 바꾼 칸을 또 바꾸면 409", nullable = true)
        String nicknameBefore,
        @Schema(description = "창을 열 때의 이메일(nicknameBefore와 같음)", nullable = true)
        String emailBefore
) {
    public MemberUpdateRequest {
        nickname = AccountRules.normalizeNickname(nickname);
        email = AccountRules.normalizeEmail(email);
        nicknameBefore = AccountRules.normalizeNickname(nicknameBefore);
        emailBefore = AccountRules.normalizeEmail(emailBefore);
        password = AccountRules.emptyToNull(password);
    }

    /** Never expose the password in logs or exception messages. */
    @Override
    public String toString() {
        return "MemberUpdateRequest[nickname=" + nickname + ", email=" + email + "]";
    }
}
