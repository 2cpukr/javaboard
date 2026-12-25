package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** What the app's SNS sign-up screen starts with, as the web's sign-up and link pages do. */
@Schema(description = "앱의 SNS 가입 화면")
public record AppSocialSignupView(
        @Schema(description = "SNS 이름", example = "카카오") String provider,
        @Schema(description = "SNS가 알려 준 닉네임. 없거나, 이미 쓰이거나, 쓸 수 없으면 null") String nickname,
        @Schema(description = "SNS가 알려 준 이메일. 없거나, 이미 쓰이거나, 쓸 수 없으면 null") String email,
        @Schema(description = "같은 이메일로 가입한 계정이 있으면 그 계정(비밀번호를 확인하고 연동할 수 있음), 없으면 null") Account account) {

    @Schema(description = "같은 이메일로 가입한 계정")
    public record Account(
            @Schema(description = "일부를 가린 아이디. SNS가 확인하지 않은 이메일이면 알리지 않고 null", example = "me*****")
            String username,
            @Schema(description = "이 계정에 연동할 수 없는 이유. 연동할 수 있으면 null") String refusal) {
    }
}
