package com.javaboard.dto.mail;

import io.swagger.v3.oas.annotations.media.Schema;

/** One of the members' mails with sample values filled in, on 메일 설정. */
@Schema(description = "예시 값을 넣은 메일 제목과 본문")
public record MailPreview(String subject, String text) {
}
