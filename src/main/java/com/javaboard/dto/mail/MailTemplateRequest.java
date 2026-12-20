package com.javaboard.dto.mail;

import io.swagger.v3.oas.annotations.media.Schema;

/** One of the members' other mails, on 메일 설정: its subject and text. */
@Schema(description = "메일 제목(한 줄, 150자까지)과 본문(텍스트, 5000자까지, 그 메일의 필수 치환어 포함)")
public record MailTemplateRequest(
        @Schema(example = "[{사이트이름}] 비밀번호 재설정") String subject,
        @Schema(example = "아래 링크에서 새 비밀번호를 정하세요.\n\n{재설정링크}") String body) {

    public MailTemplateRequest {
        subject = subject == null ? "" : subject;
        body = body == null ? "" : body;
    }
}
