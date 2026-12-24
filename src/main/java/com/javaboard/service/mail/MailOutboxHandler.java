package com.javaboard.service.mail;

import com.javaboard.domain.mail.MailFailure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.beans.factory.ObjectProvider;
import com.javaboard.service.outbox.OutboxHandler;
import com.javaboard.service.outbox.OutboxQueue;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends a mail queued by {@link MailService#send} through the SMTP server set up now; a mail queued before mail was
 * switched off is dropped, and so is a mail whose one-time link or code expired while it waited. A failing server
 * throws, so the mail is tried again. A mail queued with a {@link MailTrack} tells the {@link MailDeliveryListener}
 * beans how each try went.
 */
@Component
class MailOutboxHandler implements OutboxHandler, AdminAlertLinkSource {

    static final String KIND = "MAIL";
    private static final Logger log = LoggerFactory.getLogger(MailOutboxHandler.class);

    private final MailSettings settings;
    private final MailTransport transport;
    private final ObjectProvider<MailDeliveryListener> listeners;
    private final JsonMapper json = JsonMapper.builder().build();

    MailOutboxHandler(MailSettings settings, MailTransport transport, ObjectProvider<MailDeliveryListener> listeners) {
        this.settings = settings;
        this.transport = transport;
        this.listeners = listeners;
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
            tell(mail.track(), listener -> listener.gaveUp(mail.track(), MailFailure.EXPIRED));
            return;
        }
        var server = settings.server();
        if (server.isEmpty()) {
            tell(mail.track(), listener -> listener.gaveUp(mail.track(), MailFailure.MAIL_OFF));
            return;
        }
        try {
            transport.send(server.get(), settings.password(),
                    MailService.message(server.get(), mail.to(), mail.subject(), mail.text()));
        } catch (RuntimeException e) {
            var cause = MailFailures.of(e);
            tell(mail.track(), listener -> listener.failed(mail.track(), cause.failure(), cause.replyCode()));
            throw e;
        }
        tell(mail.track(), listener -> listener.sent(mail.track()));
    }

    @Override
    public void dropped(String payload) {
        var track = json.readValue(payload, MailService.QueuedMail.class).track();
        tell(track, listener -> listener.gaveUp(track, null));
    }

    private void tell(MailTrack track, Consumer<MailDeliveryListener> event) {
        if (track == null) {
            return;
        }
        listeners.orderedStream().forEach(listener -> {
            try {
                event.accept(listener);
            } catch (RuntimeException e) {
                log.warn("A mail delivery listener failed: {}", e.toString());
            }
        });
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(OutboxQueue.DROPPED_ALERT, "outbox:" + KIND, MailAdminService.MENU,
                "/admin/mail", "메일 설정 보기"));
    }
}
