package com.javaboard.service.mail.bounce;

import com.javaboard.domain.mail.MailBounce;
import com.javaboard.service.mail.MailProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.function.Function;

/** Brevo's reports, which carry the token typed for the webhook on its screen ({@code Authorization: Bearer ...}). */
@Component
class BrevoWebhook implements MailWebhook {

    private static final String BEARER = "Bearer ";

    @Override
    public MailProvider provider() {
        return MailProvider.BREVO;
    }

    @Override
    public boolean genuine(Function<String, String> header, byte[] body, String secret) {
        var sent = header.apply("Authorization");
        if (sent == null) {
            return false;
        }
        var token = sent.regionMatches(true, 0, BEARER, 0, BEARER.length()) ? sent.substring(BEARER.length()) : sent;
        return MessageDigest.isEqual(token.strip().getBytes(StandardCharsets.UTF_8), secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public List<MailBouncedEvent> bounced(JsonNode report) {
        var email = report.path("email").asString("");
        var reason = switch (report.path("event").asString("")) {
            case "hard_bounce", "soft_bounce" -> BounceReason.of(report.path("reason").asString(""));
            case "invalid_email" -> MailBounce.NO_ADDRESS;
            case "blocked" -> MailBounce.UNDELIVERABLE;
            // Others tell of a mail that arrived, or that is tried again ("deferred").
            default -> null;
        };
        return reason == null || email.isBlank() ? List.of() : List.of(new MailBouncedEvent(email, reason));
    }
}
