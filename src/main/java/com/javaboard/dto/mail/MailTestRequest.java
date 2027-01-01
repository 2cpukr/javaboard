package com.javaboard.dto.mail;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "테스트 메일을 받을 주소와 보낼 서비스")
public record MailTestRequest(@Schema(example = "admin@example.com") String to,
                              @Schema(description = "고른 서비스 가운데 하나(resend, brevo, smtp). 빼면 먼저 쓸 서비스부터", example = "brevo") String service) {
}
