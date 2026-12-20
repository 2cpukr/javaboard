package com.javaboard.service.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Instant;
import com.javaboard.service.outbox.OutboxHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends a mail queued by {@link MailService#send} through the SMTP server set up now; a mail queued before mail was
 * switched off is dropped, and so is a mail whose one-time link or code expired while it waited. A failing server
 * throws, so the mail is tried again.
 */
@Component
class MailOutboxHandler implements OutboxHandler {

    static final String KIND = "MAIL";
    private static final Logger log = LoggerFactory.getLogger(MailOutboxHandler.class);

    private final MailSettings settings;
    private final MailTransport transport;
    private final JsonMapper json = JsonMapper.builder().build();

    MailOutboxHandler(MailSettings settings, MailTransport transport) {
        this.settings = settings;
        this.transport = transport;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public void send(String payload) {
        var mail = json.readValue(payload, MailService.QueuedMail.class);
        if (mail.expired(Instant.now())) {
            log.info("Dropped a queued mail whose link or code had expired");
            return;
        }
        settings.server().ifPresent(server -> transport.send(server, settings.password(),
                MailService.message(server, mail.to(), mail.subject(), mail.text())));
    }
}
