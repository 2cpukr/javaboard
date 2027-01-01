package com.javaboard.dto.mail;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The tab 메일 서버 of 메일 설정: the services the mails go through with their daily limits (null: kept as they are), the
 * other SMTP server and the addresses in every mail. Keys and the password are never sent.
 */
@Schema(description = "메일 서버 설정. 키와 비밀번호는 서버 환경설정에만 둡니다.")
public record MailServerRequest(
        @Schema(description = "먼저 쓸 서비스: resend, brevo, smtp(다른 메일 서버). 빼면 그대로", example = "resend") String first,
        @Schema(description = "안 될 때 대신 쓸 서비스: resend, brevo, smtp, none. 빼면 그대로", example = "brevo") String second,
        @Schema(description = "Resend 하루 한도(0이면 없음). 빼면 그대로", example = "100") Integer resendDaily,
        @Schema(description = "Brevo 하루 한도(0이면 없음). 빼면 그대로", example = "300") Integer brevoDaily,
        @Schema(example = "smtp.example.com") String host,
        @Schema(description = "1~65535, 0이면 587", example = "587") Integer port,
        @Schema(example = "no-reply@example.com") String username,
        @Schema(description = "STARTTLS, SSL, NONE 또는 비움", example = "STARTTLS") String security,
        @Schema(example = "Javaboard <no-reply@example.com>") String from,
        @Schema(description = "메일 안 링크의 사이트 주소(경로 없이)", example = "https://example.com") String siteUrl) {

    public MailServerRequest {
        host = host == null ? "" : host;
        port = port == null ? 0 : port;
        username = username == null ? "" : username;
        security = security == null ? "" : security;
        from = from == null ? "" : from;
        siteUrl = siteUrl == null ? "" : siteUrl;
    }
}
