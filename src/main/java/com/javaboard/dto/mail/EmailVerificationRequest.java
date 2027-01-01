package com.javaboard.dto.mail;

import io.swagger.v3.oas.annotations.media.Schema;

/** Email verification at sign-up and its mail template, on 메일 설정. */
@Schema(description = "가입 이메일 인증 설정과 인증 메일 양식. 치환어: {사이트이름}, {인증링크}(필수), {유효시간}")
public record EmailVerificationRequest(
        @Schema(description = "켜면 새 회원은 레벨 1, 인증하면 레벨 2. 메일 서버가 설정되어 있어야 합니다.") boolean enabled,
        @Schema(description = "인증 링크 유효 시간(1~168)", example = "24") Integer hours,
        @Schema(example = "[{사이트이름}] 회원가입 이메일 인증 입니다") String subject,
        @Schema(description = "텍스트 본문, {인증링크} 필수") String body) {

    public EmailVerificationRequest {
        hours = hours == null ? -1 : hours;
        subject = subject == null ? "" : subject;
        body = body == null ? "" : body;
    }
}
