package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** A new app sign-in, also right after signing up: its tokens and who signed in. */
@Schema(description = "앱 로그인 결과(가입도 바로 로그인됨)")
public record AppSignInView(AppTokens tokens, AppMemberView member) {
}
