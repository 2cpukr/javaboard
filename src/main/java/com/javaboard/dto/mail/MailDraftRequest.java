package com.javaboard.dto.mail;

import io.swagger.v3.oas.annotations.media.Schema;

/** One of the members' mails as it stands in the boxes of 메일 설정, saved or not, to preview or send as a test. */
@Schema(description = "저장하지 않아도 되는 메일 제목과 본문(저장과 같은 규칙)")
public record MailDraftRequest(
        @Schema(example = "[{사이트이름}] 비밀번호 재설정") String subject,
        @Schema(example = "아래 링크에서 새 비밀번호를 정하세요.\n\n{재설정링크}") String body,
        @Schema(description = "가입 인증 메일만: 링크 유효 시간(1~168)", example = "24") Integer hours,
        @Schema(description = "테스트로 보낼 때 받을 주소", example = "admin@example.com") String to) {

    public MailDraftRequest {
        subject = subject == null ? "" : subject;
        body = body == null ? "" : body;
        hours = hours == null ? -1 : hours;
    }
}
