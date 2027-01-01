package com.javaboard.support;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/** What Resend and Brevo send when a mail came back, as their documents show it, for a site {@link WithMailServices}. */
public final class MailReports {

    public static final String RESEND = "/webhooks/mail/resend";
    public static final String BREVO = "/webhooks/mail/brevo";

    private MailReports() {
    }

    public static String resend(String to, String type, String subType, String diagnostic) {
        return """
                {"type":"email.bounced","created_at":"2027-01-01T00:00:00Z","data":{"email_id":"1","to":["%s"],
                 "bounce":{"type":"%s","subType":"%s","message":"The recipient's email provider sent a hard bounce message.",
                 "diagnosticCode":["%s"]}}}""".formatted(to, type, subType, diagnostic);
    }

    public static String brevo(String event, String to, String reason) {
        return """
                {"event":"%s","email":"%s","id":1,"reason":"%s","ts_event":1767225600}""".formatted(event, to, reason);
    }

    /** The headers of a report Resend signs at {@code at}. */
    public static Map<String, String> signed(String body, Instant at) throws Exception {
        var time = String.valueOf(at.getEpochSecond());
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("fake-resend-webhook-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        var signature = Base64.getEncoder().encodeToString(mac.doFinal(("msg_1." + time + "." + body).getBytes(StandardCharsets.UTF_8)));
        // A secret being replaced signs twice.
        return Map.of("svix-id", "msg_1", "svix-timestamp", time, "svix-signature", "v1,bm90LXRoaXMtb25l v1," + signature);
    }

    public static Map<String, String> token(String token) {
        return Map.of("Authorization", "Bearer " + token);
    }
}
