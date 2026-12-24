package com.javaboard.service.outbox;

import com.javaboard.domain.outbox.OutboxJob;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.outbox.OutboxJobRepository;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.StatusGauge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Messages to other servers (mails, app pushes) kept in the database (V59 {@code outbox_jobs}) until sent, so a slow
 * or failing mail or push server never holds a request, and nothing is lost when it fails or this server restarts.
 * {@link #add} writes the message in the caller's transaction (a message about something that was rolled back is
 * never sent); after the commit a background thread sends what is due, and a scheduled task
 * ({@code javaboard.outbox.interval}, {@link #work}) sends what is left. Each kind has a line of its own ({@link Lane}),
 * so a password reset mail never waits for the pushes of a notice to every member. A failed message is tried again after 1, 2, 4 and 8 minutes
 * and dropped after {@value #MAX_ATTEMPTS} tries (admin alert {@value #DROPPED_ALERT}). Servers share the queue: a server claims a message first, and a claim
 * older than {@link #CLAIM_FOR} (the server stopped) is taken again. Property {@code javaboard.outbox.async=false}
 * sends in the committing thread (tests).
 */
@Component
public class OutboxQueue implements StatusGauge, DisposableBean, AdminAlertLinkSource {

    static final int MAX_ATTEMPTS = 5;
    /** The admin alert raised when a message is dropped. */
    public static final String DROPPED_ALERT = "SEND_DROPPED";
    static final Duration CLAIM_FOR = Duration.ofMinutes(10);
    private static final int BATCH = 50;
    private static final Logger log = LoggerFactory.getLogger(OutboxQueue.class);

    private final OutboxJobRepository jobs;
    private final ObjectProvider<OutboxHandler> handlerBeans;
    private volatile Map<String, Lane> lanes;
    private final TransactionTemplate transaction;
    private final AdminAlerts alerts;
    private final NewTransaction separate;
    private final boolean async;

    /** The senders are looked up on first use: they may themselves queue messages (a push sender uses this queue). */
    public OutboxQueue(OutboxJobRepository jobs, ObjectProvider<OutboxHandler> handlers,
                       TransactionTemplate transaction, NewTransaction separate, AdminAlerts alerts,
                       @Value("${javaboard.outbox.async:true}") boolean async) {
        this.jobs = jobs;
        this.alerts = alerts;
        this.handlerBeans = handlers;
        this.transaction = transaction;
        this.separate = separate;
        this.async = async;
    }

    /** Queues a message (in the caller's transaction, when there is one); it is sent once that commits. */
    public void add(String kind, String payload) {
        var lane = lanes().get(kind);
        if (lane == null) {
            throw new IllegalArgumentException("No sender for " + kind);
        }
        transaction.executeWithoutResult(status -> jobs.save(new OutboxJob(kind, payload)));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    lane.kick();
                }
            });
        } else {
            lane.kick();
        }
    }

    @JobLabel("보낼 메일·푸시 다시 보내기")
    @Scheduled(fixedDelayString = "${javaboard.outbox.interval:30s}")
    public void work() {
        var lanes = lanes();
        if (!lanes.isEmpty()) {
            transaction.executeWithoutResult(status -> jobs.deleteOtherKinds(lanes.keySet()));
            lanes.values().forEach(Lane::kick);
        }
    }

    /** The messages of one kind, oldest first, as many on the way at once as its {@link OutboxHandler#atOnce} says. */
    private final class Lane implements AutoCloseable {

        private final OutboxHandler handler;
        /** Looks for what is due and hands it out (one thread; a kick while it works makes it look again). */
        private final ExecutorService worker;
        private final ExecutorService senders;
        private final AtomicBoolean again = new AtomicBoolean();

        private Lane(OutboxHandler handler) {
            this.handler = handler;
            var threads = Thread.ofVirtual().name("outbox-" + handler.kind() + "-", 0).factory();
            this.worker = async ? Executors.newSingleThreadExecutor(threads) : null;
            this.senders = async && handler.atOnce() > 1 ? Executors.newFixedThreadPool(handler.atOnce(), threads) : null;
        }

        /** Sends what is due now, in the background (in this thread when not {@code async}). */
        private void kick() {
            if (worker == null) {
                separate.run(this::sendDue);
                return;
            }
            if (again.getAndSet(true)) {
                return;
            }
            worker.execute(() -> {
                while (again.getAndSet(false)) {
                    try {
                        sendDue();
                    } catch (RuntimeException e) {
                        log.warn("Sending queued messages failed: {}", e.toString());
                    }
                }
            });
        }

        private void sendDue() {
            while (true) {
                var now = Instant.now();
                var due = jobs.findDue(handler.kind(), now, now.minus(CLAIM_FOR), Limit.of(BATCH));
                if (senders == null) {
                    due.forEach(job -> send(handler, job));
                } else {
                    CompletableFuture.allOf(due.stream()
                            .map(job -> CompletableFuture.runAsync(() -> send(handler, job), senders))
                            .toArray(CompletableFuture[]::new)).join();
                }
                if (due.size() < BATCH) {
                    return;
                }
            }
        }

        @Override
        public void close() {
            if (worker != null) {
                worker.shutdown();
            }
            if (senders != null) {
                senders.shutdown();
            }
        }
    }

    private void send(OutboxHandler handler, OutboxJob job) {
        var now = Instant.now();
        Integer claimed = transaction.execute(status -> jobs.claim(job.getId(), now, now.minus(CLAIM_FOR)));
        if (claimed == null || claimed == 0) {
            return;
        }
        int attempt = job.getAttempts() + 1;
        try {
            handler.send(job.getPayload());
            transaction.executeWithoutResult(status -> jobs.deleteJob(job.getId()));
        } catch (RuntimeException e) {
            if (attempt >= MAX_ATTEMPTS) {
                log.warn("Dropping a {} message after {} tries: {}", job.getKind(), attempt, e.getClass().getSimpleName());
                transaction.executeWithoutResult(status -> jobs.deleteJob(job.getId()));
                try {
                    handler.dropped(job.getPayload());
                } catch (RuntimeException dropFailed) {
                    log.warn("Telling the {} sender of a dropped message failed: {}", job.getKind(), dropFailed.toString());
                }
                // One open alert per kind (repeats counted on it): the mail or push server is likely down.
                synchronized (alerts) {
                    alerts.raise(DROPPED_ALERT, "outbox:" + job.getKind(), "보내기 포기: " + job.getKind(),
                            MAX_ATTEMPTS + "번 실패해 버렸습니다(" + e.getClass().getSimpleName() + "). 메일·푸시 서버 설정과 앱 로그를 확인하세요.");
                }
            } else {
                log.info("Sending a {} message failed ({}), trying again later", job.getKind(), e.getClass().getSimpleName());
                var next = Instant.now().plus(Duration.ofMinutes(1L << (attempt - 1)));
                transaction.executeWithoutResult(status -> jobs.retryAt(job.getId(), next));
            }
        }
    }

    private Map<String, Lane> lanes() {
        var known = lanes;
        if (known == null) {
            synchronized (this) {
                known = lanes;
                if (known == null) {
                    known = handlerBeans.orderedStream()
                            .collect(Collectors.toUnmodifiableMap(OutboxHandler::kind, Lane::new));
                    lanes = known;
                }
            }
        }
        return known;
    }

    @Override
    public List<Reading> readings() {
        long waiting = jobs.count();
        return List.of(new Reading("보낼 메일·푸시", waiting + "개",
                "보내지 못해 다시 보낼 것이 남아 있으면 메일 설정이나 푸시 설정, 서버 로그를 봅니다", waiting > 0));
    }

    @Override
    public void destroy() {
        var known = lanes;
        if (known != null) {
            known.values().forEach(Lane::close);
        }
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(DROPPED_ALERT, "outbox:MAIL", MailAdminService.MENU, "/admin/mail", "메일 설정 보기"));
    }
}
