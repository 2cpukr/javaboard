package com.javaboard.service.emergency;

import com.javaboard.domain.emergency.EmergencyAlertSend;
import com.javaboard.domain.emergency.TelegramRecipient;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.emergency.EmergencyAlertSendRepository;
import com.javaboard.repository.emergency.TelegramRecipientRepository;
import com.javaboard.service.settings.GeneralSiteSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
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
 * that raised it. Records older than {@value #KEEP_DAYS} days are deleted as new ones are written.
 */
@Service
public class EmergencyAlerts {

    static final int KEEP_DAYS = 90;
    static final int SHOWN = 30;
    private static final Logger log = LoggerFactory.getLogger(EmergencyAlerts.class);

    private final TelegramRecipientRepository recipients;
    private final EmergencyAlertSendRepository sends;
    private final TelegramSender sender;
    private final NewTransaction transaction;
    private final GeneralSiteSettings site;
    private final boolean async;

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
            return transaction.get(() -> recipients.findAllByOrderByIdAsc().stream().anyMatch(r -> r.receives(kind)));
        } catch (RuntimeException e) {
            log.error("Emergency alert recipients not read: {}", e.getMessage());
            return false;
        }
    }

    /** Sends {@code title} and {@code message} of {@code kind} once per {@code dedupeKey}. */
    public void send(String kind, String dedupeKey, String title, String message) {
        try {
            var to = transaction.get(() -> recipients.findAllByOrderByIdAsc().stream().filter(r -> r.receives(kind)).toList());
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
            Runnable work = () -> deliver(id, to, text);
            if (async) {
                Thread.ofVirtual().name("emergency-alert").start(work);
            } else {
                work.run();
            }
        } catch (RuntimeException e) {
            log.error("Emergency alert {} not sent: {}", dedupeKey, e.getMessage());
        }
    }

    /** The message as recipients see it: the site's name, the title and the message. */
    String text(String title, String message) {
        var name = transaction.get(site::title);
        return "[" + name + "] 긴급 알림: " + title + (message == null || message.isBlank() ? "" : "\n" + message);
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

    private void deliver(Long id, List<TelegramRecipient> to, String text) {
        int failures = 0;
        for (var recipient : to) {
            if (!sender.send(recipient.getChatId(), text).sent()) {
                failures++;
            }
        }
        int failed = failures;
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
