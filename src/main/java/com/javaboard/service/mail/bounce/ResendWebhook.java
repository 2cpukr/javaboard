package com.javaboard.service.mail.bounce;

import com.javaboard.domain.mail.MailBounce;
import com.javaboard.service.mail.MailProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.function.Function;

/**
 * Resend's reports ({@code email.bounced}), signed the svix way: HMAC-SHA256 of "id.time.body" with the secret of the
 * webhook ({@code whsec_...}), and no older than {@link #TOLERANCE}, so one caught on its way cannot be sent again later.
 */
@Component
class ResendWebhook implements MailWebhook {

    static final Duration TOLERANCE = Duration.ofMinutes(5);
    private static final String SECRET_PREFIX = "whsec_";
    private static final String VERSION = "v1,";

    @Override
    public MailProvider provider() {
        return MailProvider.RESEND;
    }

    @Override
    public boolean genuine(Function<String, String> header, byte[] body, String secret) {
        var id = header.apply("svix-id");
        var time = header.apply("svix-timestamp");
        var signatures = header.apply("svix-signature");
        if (id == null || time == null || signatures == null || !recent(time)) {
            return false;
        }
        var expected = sign(id, time, body, secret).getBytes(StandardCharsets.UTF_8);
        boolean matches = false;
        for (var signature : signatures.split(" ")) {
            matches |= signature.startsWith(VERSION) && MessageDigest.isEqual(expected,
                    signature.substring(VERSION.length()).getBytes(StandardCharsets.UTF_8));
        }
        return matches;
    }

    private static boolean recent(String time) {
        try {
            return Duration.between(Instant.ofEpochSecond(Long.parseLong(time)), Instant.now()).abs().compareTo(TOLERANCE) <= 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static String sign(String id, String time, byte[] body, String secret) {
        try {
            var key = Base64.getDecoder().decode(secret.startsWith(SECRET_PREFIX) ? secret.substring(SECRET_PREFIX.length()) : secret);
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            mac.update((id + "." + time + ".").getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(mac.doFinal(body));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("JAVABOARD_RESEND_WEBHOOK_SECRET is not a signing secret", e);
        }
    }

    @Override
    public List<MailBouncedEvent> bounced(JsonNode report) {
        var bounce = report.path("data").path("bounce");
        var kind = bounce.path("subType").asString("");
        if (!"email.bounced".equals(report.path("type").asString(""))
                // Put off for now: the mail may still arrive.
                || "Transient".equals(bounce.path("type").asString("")) && "General".equals(kind)) {
            return List.of();
        }
        var reason = "MailboxFull".equals(kind) ? MailBounce.MAILBOX_FULL
                : BounceReason.of(bounce.path("diagnosticCode") + " " + bounce.path("message").asString(""));
        var to = report.path("data").path("to");
        return (to.isArray() ? to.valueStream().toList() : List.of(to)).stream().map(address -> address.asString(""))
                .filter(address -> !address.isBlank()).map(address -> new MailBouncedEvent(address, reason)).toList();
    }
}
