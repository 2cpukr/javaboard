package com.javaboard.dto.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.EmailField;
import com.javaboard.dto.common.NicknameField;
import com.javaboard.dto.common.PasswordField;
import com.javaboard.dto.common.UsernameField;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** An administrator registering a member: the same field rules as the sign-up form ({@code RegisterForm}). */
@Schema(description = "회원 수동 등록 요청")
public record MemberCreateRequest(
        @UsernameField
        @Schema(description = "로그인 아이디. 앞뒤 공백을 제거하고 소문자로 변환합니다.", example = "member01")
        String username,
        @PasswordField
        @Schema(description = "비밀번호. 저장 시 BCrypt로 암호화합니다.", example = "S3cure!pass", accessMode = Schema.AccessMode.WRITE_ONLY)
        String password,
        @EmailField
        @Schema(description = "이메일. 앞뒤 공백을 제거하고 소문자로 변환합니다.", example = "member01@example.com")
        String email,
        @NicknameField
        @Schema(description = "닉네임. 앞뒤 공백을 제거합니다.", example = "회원01")
        String nickname,
        @Size(max = 20)
        @Schema(description = "부여할 회원그룹 코드(활성 그룹만). 비우면 그룹 없이 등록합니다.", example = "[\"COMPANY\", \"SELLER\"]")
        List<@NotBlank String> groupCodes
) {
    public MemberCreateRequest {
        username = AccountRules.normalizeUsername(username);
        email = AccountRules.normalizeEmail(email);
        nickname = AccountRules.normalizeNickname(nickname);
        groupCodes = groupCodes == null ? List.of() : List.copyOf(groupCodes);
    }

    /** Never expose the password in logs or exception messages. */
    @Override
    public String toString() {
        return "MemberCreateRequest[username=" + username + ", email=" + email + ", nickname=" + nickname
                + ", groupCodes=" + groupCodes + "]";
    }
}
