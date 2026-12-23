package com.javaboard.service.emergency;

import com.javaboard.domain.emergency.EmergencyAlertSend;
import com.javaboard.domain.emergency.TelegramRecipient;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.emergency.EmergencyAlertSendRepository;
import com.javaboard.repository.emergency.TelegramRecipientRepository;
import com.javaboard.service.settings.GeneralSiteSettings;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Sends emergency alerts on Telegram to the recipients who chose their kind ({@link EmergencyAlertKind}). Each event is
 * sent once: its {@code dedupeKey} is written first ({@code emergency_alert_sends}, unique, so a second server or a
 * repeat finds it and sends nothing), then the messages go out off the caller's thread ({@code javaboard.emergency.async},
 * tests send at once) and the number of failures is written back. Sending never throws, so it cannot stop the work
 * that raised it. Who gets what is also kept in memory, read again every {@code javaboard.emergency.recipient-refresh}
 * (1 minute), for the alerts about the database itself ({@link #sendWithoutDatabase}). Records older than {@value #KEEP_DAYS} days are deleted as new ones are written.
 */
@Service
public class EmergencyAlerts {

    static final int KEEP_DAYS = 90;
    static final int SHOWN = 30;
    private static final Logger log = LoggerFactory.getLogger(EmergencyAlerts.class);

    private record Remembered(String siteName, List<TelegramRecipient> recipients) {
        List<TelegramRecipient> of(String kind) {
            return recipients.stream().filter(recipient -> recipient.receives(kind)).toList();
        }
    }

    /** Who gets alerts of a kind as they were when read ({@link #receivers}). */
    public static final class Receivers {

        private final String kind;
        private final List<TelegramRecipient> to;

        private Receivers(String kind, List<TelegramRecipient> to) {
            this.kind = kind;
            this.to = to;
        }
    }

    private final TelegramRecipientRepository recipients;
    private final EmergencyAlertSendRepository sends;
    private final TelegramSender sender;
    private final NewTransaction transaction;
    private final GeneralSiteSettings site;
    private final boolean async;
    /** The site's name and the recipients as last read. */
    private volatile Remembered remembered = new Remembered("", List.of());

    public EmergencyAlerts(TelegramRecipientRepository recipients, EmergencyAlertSendRepository sends,
                           TelegramSender sender, NewTransaction transaction, GeneralSiteSettings site,
                           @Value("${javaboard.emergency.async:true}") boolean async) {
        this.recipients = recipients;
        this.sends = sends;
        this.sender = sender;
        this.transaction = transaction;
        this.site = site;
        this.async = async;
    }

    /** Whether anyone gets alerts of {@code kind}, so a kind can skip the work of finding out whether to send. */
    public boolean anyReceives(String kind) {
        try {
            return !read().of(kind).isEmpty();
        } catch (RuntimeException e) {
            log.error("Emergency alert recipients not read: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Who gets alerts of {@code kind} by what is committed now, for an alert about a change that takes some of them
     * away: read before the change commits, given to {@link #send(Receivers, String, String, String)} after.
     */
    public Receivers receivers(String kind) {
        try {
            return new Receivers(kind, read().of(kind));
        } catch (RuntimeException e) {
            log.error("Emergency alert recipients not read: {}", e.getMessage());
            return new Receivers(kind, List.of());
        }
    }

    /** Sends {@code title} and {@code message} of {@code kind} once per {@code dedupeKey}. */
    public void send(String kind, String dedupeKey, String title, String message) {
        send(receivers(kind), dedupeKey, title, message);
    }

    /** {@link #send(String, String, String, String)} to the recipients read earlier. */
    public void send(Receivers receivers, String dedupeKey, String title, String message) {
        try {
            var kind = receivers.kind;
            var to = receivers.to;
            if (to.isEmpty()) {
                return;
            }
            if (!sender.configured()) {
                log.warn("Emergency alert {} not sent: no Telegram bot token", dedupeKey);
                return;
            }
            var id = claim(kind, dedupeKey, title, to.size());
            if (id == null) {
                return;
            }
            var text = text(title, message);
            start(() -> saveFailures(id, deliver(to, text)));
        } catch (RuntimeException e) {
            log.error("Emergency alert {} not sent: {}", dedupeKey, e.getMessage());
        }
    }

    /**
     * Sends {@code title} and {@code message} of {@code kind} to the recipients remembered, without touching the
     * database: for an alert that the database is in trouble. Nothing is recorded, so the caller sends each event once.
     */
    public void sendWithoutDatabase(String kind, String title, String message) {
        var known = remembered;
        var to = known.of(kind);
        if (!to.isEmpty() && sender.configured()) {
            start(() -> deliver(to, text(known.siteName(), title, message)));
        }
    }

    @JobLabel("긴급 알림 받는 사람 읽어 두기")
    @Scheduled(fixedDelayString = "${javaboard.emergency.recipient-refresh:1m}",
            initialDelayString = "${javaboard.emergency.recipient-refresh:1m}")
    public void remember() {
        if (sender.configured()) {
            read();
        }
    }

    private Remembered read() {
        return remembered = transaction.get(() -> new Remembered(site.title(), recipients.findAllByOrderByIdAsc()));
    }

    private void start(Runnable work) {
        if (async) {
            Thread.ofVirtual().name("emergency-alert").start(work);
        } else {
            work.run();
        }
    }

    /** The message as recipients see it: the site's name, the title and the message. */
    String text(String title, String message) {
        return text(transaction.get(site::title), title, message);
    }

    private static String text(String siteName, String title, String message) {
        return "[" + siteName + "] 긴급 알림: " + title + (message == null || message.isBlank() ? "" : "\n" + message);
    }

    /** Writes the send, or {@code null} when it was already written (here or by another server). */
    private Long claim(String kind, String dedupeKey, String title, int count) {
        try {
            return transaction.get(() -> {
                if (sends.existsByDedupeKey(dedupeKey)) {
                    return null;
                }
                sends.deleteBefore(Instant.now().minus(Duration.ofDays(KEEP_DAYS)));
                return sends.saveAndFlush(new EmergencyAlertSend(kind, dedupeKey, title, count)).getId();
            });
        } catch (DataIntegrityViolationException e) {
            return null;
        }
    }

    /** Sends to each recipient and returns how many did not get it. */
    private int deliver(List<TelegramRecipient> to, String text) {
        int failures = 0;
        for (var recipient : to) {
            if (!sender.send(recipient.getChatId(), text).sent()) {
                failures++;
            }
        }
        return failures;
    }

    private void saveFailures(Long id, int failed) {
        try {
            transaction.run(() -> sends.findById(id).ifPresent(send -> send.sent(failed)));
        } catch (RuntimeException e) {
            log.error("Emergency alert {} result not saved: {}", id, e.getMessage());
        }
    }

    /** The latest {@value #SHOWN} sends, newest first. */
    @Transactional(readOnly = true)
    public List<EmergencyAlertSend> recent() {
        return sends.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, SHOWN));
    }
}
