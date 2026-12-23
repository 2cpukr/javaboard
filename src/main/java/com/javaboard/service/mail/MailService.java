package com.javaboard.service.mail;

import java.time.Instant;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends the site's plain-text mails through the SMTP server of {@link MailSettings}. A mail is queued in the database
 * ({@link OutboxQueue}, in the caller's transaction) and sent by {@link MailOutboxHandler} after the commit, so a page
 * answers equally fast whether or not a mail went out (account recovery must not tell who is a member), a slow or
 * failing mail server never holds a request, and a failed mail is tried again. Failures are logged without the address
 * or the content. Only the administrators' test mail waits for the server, to show what went wrong.
 */
@Service
public class MailService {

    private final MailSettings settings;
    private final MailTransport transport;
    private final OutboxQueue outbox;
    private final JsonMapper json = JsonMapper.builder().build();

    public MailService(MailSettings settings, MailTransport transport, OutboxQueue outbox) {
        this.settings = settings;
        this.transport = transport;
        this.outbox = outbox;
    }

    public boolean available() {
        return settings.configured();
    }

    /** Queues a plain-text mail; does nothing when mail is not set up. */
    public void send(String to, String subject, String text) {
        send(to, subject, text, null);
    }

    /**
     * Queues a mail carrying a one-time link or code that stops working at {@code expiresAt}: if it is still waiting
     * then (mail server down, a restored backup), it is dropped rather than sent useless (review 04 S03).
     */
    public void send(String to, String subject, String text, Instant expiresAt) {
        send(to, subject, text, expiresAt, null);
    }

    /**
     * Like {@link #send(String, String, String, Instant)}, and the {@link MailDeliveryListener} beans hear what became
     * of it under {@code track} (null: nobody).
     */
    public void send(String to, String subject, String text, Instant expiresAt, MailTrack track) {
        if (settings.configured()) {
            outbox.add(MailOutboxHandler.KIND, json.writeValueAsString(new QueuedMail(to, subject, text,
                    expiresAt == null ? null : expiresAt.toEpochMilli(), track)));
        }
    }

    /**
     * A queued mail ({@code outbox_jobs.payload}); {@code expiresAt} (epoch milliseconds) only for a link or code,
     * {@code track} only when a sender follows it.
     */
    record QueuedMail(String to, String subject, String text, Long expiresAt, MailTrack track) {

        boolean expired(Instant now) {
            return expiresAt != null && now.toEpochMilli() >= expiresAt;
        }
    }

    /**
     * Sends at once and waits for the server; throws the {@code MailException} when it fails and
     * {@link IllegalStateException} when mail is not set up.
     */
    public void sendNow(String to, String subject, String text) {
        var server = settings.server().orElseThrow(() -> new IllegalStateException("mail is not set up"));
        transport.send(server, settings.password(), message(server, to, subject, text));
    }

    /** An absolute link to a path of this site, for mails; only when {@link #available()}. */
    public String link(String path) {
        return settings.server().map(server -> server.link(path)).orElseThrow();
    }

    static SimpleMailMessage message(MailServer server, String to, String subject, String text) {
        var message = new SimpleMailMessage();
        message.setFrom(server.from());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        return message;
    }
}
