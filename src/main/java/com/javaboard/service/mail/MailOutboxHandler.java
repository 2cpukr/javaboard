package com.javaboard.service.mail;

import com.javaboard.service.outbox.OutboxHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends a mail queued by {@link MailService#send} through the SMTP server set up now; a mail queued before mail was
 * switched off is dropped. A failing server throws, so the mail is tried again.
 */
@Component
class MailOutboxHandler implements OutboxHandler {

    static final String KIND = "MAIL";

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
        settings.server().ifPresent(server -> transport.send(server, settings.password(),
                MailService.message(server, mail.to(), mail.subject(), mail.text())));
    }
}
