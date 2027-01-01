package com.javaboard.service.mail;

import java.time.Instant;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends the site's plain-text mails through the servers of {@link MailRoutes}. A mail is queued in the database
 * ({@link OutboxQueue}, in the caller's transaction) and sent by {@link MailOutboxHandler} after the commit, so a page
 * answers equally fast whether or not a mail went out (account recovery must not tell who is a member), a slow or
 * failing mail server never holds a request, and a failed mail is tried again. Failures are logged without the address
 * or the content. Only the administrators' test mail waits for the server, to show what went wrong.
 */
@Service
public class MailService {

    private final MailRoutes routes;
    private final MailSettings settings;
    private final MailDispatch dispatch;
    private final OutboxQueue outbox;
    private final JsonMapper json = JsonMapper.builder().build();

    public MailService(MailRoutes routes, MailSettings settings, MailDispatch dispatch, OutboxQueue outbox) {
        this.routes = routes;
        this.settings = settings;
        this.dispatch = dispatch;
        this.outbox = outbox;
    }

    public boolean available() {
        return routes.available();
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
        if (routes.available()) {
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
     * Sends at once and waits for the server, through {@code provider} alone or, when null, as {@link #send} would;
     * throws the {@code MailException} when it fails and {@link IllegalStateException} when mail is not set up.
     */
    public void sendNow(MailProvider provider, String to, String subject, String text) {
        if (provider == null) {
            dispatch.send(to, subject, text);
        } else {
            dispatch.send(provider, to, subject, text);
        }
    }

    /** An absolute link to a path of this site, for mails; only when {@link #available()}. */
    public String link(String path) {
        return settings.siteUrl() + path;
    }
}
