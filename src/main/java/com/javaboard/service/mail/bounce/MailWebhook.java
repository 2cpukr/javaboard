package com.javaboard.service.mail.bounce;

import com.javaboard.service.mail.MailProvider;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.function.Function;

/** How a mail service reports what became of a mail ({@link MailBounces}); a new service is a new bean. */
interface MailWebhook {

    MailProvider provider();

    /** Whether the report comes from the service: {@code header} gives a request header or null, {@code secret} is never empty. */
    boolean genuine(Function<String, String> header, byte[] body, String secret);

    /** The mails the report says came back for good; empty for anything else it tells. */
    List<MailBouncedEvent> bounced(JsonNode report);
}
