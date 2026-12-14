package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * The ways a member can confirm who they are once more (본인 재확인) before changing their email, setting their first
 * password or withdrawing; only accounts without a password need it. With no way at all they ask an administrator.
 */
public record ReauthOptions(
        @Schema(description = "필요한 계정인지(비밀번호가 없는 SNS 가입 계정)") boolean required,
        @Schema(description = "다시 로그인해 확인할 수 있는 연동 SNS(provider id)") List<String> providers,
        @Schema(description = "인증된 이메일로 확인 코드를 받을 수 있음") boolean email) {

    /** No way left: the member asks an administrator. */
    public boolean none() {
        return providers.isEmpty() && !email;
    }
}
