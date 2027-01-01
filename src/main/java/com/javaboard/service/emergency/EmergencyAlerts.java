package com.javaboard.service.emergency;

import com.javaboard.domain.emergency.EmergencyAlertSend;
import com.javaboard.domain.emergency.EmergencyRecipient;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.emergency.EmergencyAlertSendRepository;
import com.javaboard.repository.emergency.EmergencyRecipientRepository;
import com.javaboard.service.mail.UrgentMail;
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
import java.util.function.Function;

/**
 * Mails emergency alerts to the recipients who chose their kind ({@link EmergencyAlertKind}). Each event is
 * sent once: its {@code dedupeKey} is written first ({@code emergency_alert_sends}, unique, so a second server or a
 * repeat finds it and sends nothing), then the mails go out off the caller's thread ({@code javaboard.emergency.async},
 * tests send at once; not through the mail queue, which is in the database) and the number of failures is written back. Sending never throws, so it cannot stop the work
 * that raised it. Who gets what and the mail servers are also kept in memory, read again every {@code javaboard.emergency.recipient-refresh}
 * (1 minute), for the alerts about the database itself ({@link #sendWithoutDatabase}). Records older than {@value #KEEP_DAYS} days are deleted as new ones are written.
 */
@Service
public class EmergencyAlerts {

    static final int KEEP_DAYS = 90;
    static final int SHOWN = 30;
    private static final String FOOT = "\n\n받는 사람과 받을 알림은 관리자 \"긴급 알림\"에서 바꿀 수 있습니다.";
    private static final Logger log = LoggerFactory.getLogger(EmergencyAlerts.class);

    private record Remembered(String siteName, UrgentMail.Servers servers, List<EmergencyRecipient> recipients) {
        Receivers of(String kind) {
            return new Receivers(kind, servers, recipients.stream().filter(recipient -> recipient.receives(kind)).toList());
        }
    }

    /** Who gets alerts of a kind, and the mail servers, as they were when read ({@link #receivers}). */
    public static final class Receivers {

        private final String kind;
        private final UrgentMail.Servers servers;
        private final List<EmergencyRecipient> to;

        private Receivers(String kind, UrgentMail.Servers servers, List<EmergencyRecipient> to) {
            this.kind = kind;
            this.servers = servers;
            this.to = to;
        }
    }

    private final EmergencyRecipientRepository recipients;
    private final EmergencyAlertSendRepository sends;
    private final UrgentMail mail;
    private final NewTransaction transaction;
    private final GeneralSiteSettings site;
    private final boolean async;
    /** The site's name and the recipients as last read. */
    private volatile Remembered remembered = new Remembered("", UrgentMail.Servers.NONE, List.of());

    public EmergencyAlerts(EmergencyRecipientRepository recipients, EmergencyAlertSendRepository sends,
                           UrgentMail mail, NewTransaction transaction, GeneralSiteSettings site,
                           @Value("${javaboard.emergency.async:true}") boolean async) {
        this.recipients = recipients;
        this.sends = sends;
        this.mail = mail;
        this.transaction = transaction;
        this.site = site;
        this.async = async;
    }

    /** Whether anyone gets alerts of {@code kind}, so a kind can skip the work of finding out whether to send. */
    public boolean anyReceives(String kind) {
        try {
            return !read().of(kind).to.isEmpty();
        } catch (RuntimeException e) {
            log.error("Emergency alert recipients not read: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Who gets alerts of {@code kind} by what is committed now, for an alert about a change that takes some of them
     * away or points the mails to another server: read before the change commits, given to {@link #send(Receivers, String, String, String)} after.
     */
    public Receivers receivers(String kind) {
        try {
            return read().of(kind);
        } catch (RuntimeException e) {
            log.error("Emergency alert recipients not read: {}", e.getMessage());
            return new Receivers(kind, UrgentMail.Servers.NONE, List.of());
        }
    }

    /** Sends {@code title} and {@code message} of {@code kind} once per {@code dedupeKey}. */
    public void send(String kind, String dedupeKey, String title, String message) {
        mail(receivers(kind), dedupeKey, title, message);
    }

    /**
     * {@link #send(String, String, String, String)} to the recipients read earlier through the mail servers of then,
     * and those of now when they no longer take it (or there were none).
     */
    public void send(Receivers receivers, String dedupeKey, String title, String message) {
        var now = receivers(receivers.kind);
        mail(new Receivers(receivers.kind, receivers.servers.then(now.servers), receivers.to), dedupeKey, title, message);
    }

    private void mail(Receivers receivers, String dedupeKey, String title, String message) {
        try {
            var kind = receivers.kind;
            var to = receivers.to;
            if (to.isEmpty()) {
                return;
            }
            if (!receivers.servers.any()) {
                log.warn("Emergency alert {} not sent: mail is not set up", dedupeKey);
                return;
            }
            var id = claim(kind, dedupeKey, title, to.size());
            if (id == null) {
                return;
            }
            var subject = subject(remembered.siteName(), title);
            var text = text(title, message);
            start(() -> saveFailures(id, failures(to, recipient -> mail.send(receivers.servers, recipient, subject, text))));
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
        var receivers = known.of(kind);
        if (!receivers.to.isEmpty() && receivers.servers.any()) {
            start(() -> failures(receivers.to, recipient -> mail.sendWithoutDatabase(receivers.servers, recipient,
                    subject(known.siteName(), title), text(title, message))));
        }
    }

    @JobLabel("긴급 알림 받는 사람 읽어 두기")
    @Scheduled(fixedDelayString = "${javaboard.emergency.recipient-refresh:1m}",
            initialDelayString = "${javaboard.emergency.recipient-refresh:1m}")
    public void remember() {
        read();
    }

    private Remembered read() {
        return remembered = transaction.get(() -> new Remembered(site.title(), mail.servers(), recipients.findAllByOrderByIdAsc()));
    }

    private void start(Runnable work) {
        if (async) {
            Thread.ofVirtual().name("emergency-alert").start(work);
        } else {
            work.run();
        }
    }

    /** Mails {@code title} and {@code message} to one address as an alert would go now, and waits for the server. */
    UrgentMail.Result test(String email, String title, String message) {
        var now = read();
        return mail.send(now.servers(), email, subject(now.siteName(), title), text(title, message));
    }

    /** One line: a title may hold what came with a request. */
    private static String subject(String siteName, String title) {
        return ("[" + siteName + "] 긴급 알림: " + title).replaceAll("\\s+", " ");
    }

    private static String text(String title, String message) {
        return title + (message == null || message.isBlank() ? "" : "\n\n" + message) + FOOT;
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
    private static int failures(List<EmergencyRecipient> to, Function<String, UrgentMail.Result> send) {
        int failures = 0;
        for (var recipient : to) {
            if (!send.apply(recipient.getEmail()).sent()) {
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
