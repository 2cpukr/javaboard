package com.javaboard.service.outbox;

import com.javaboard.domain.outbox.OutboxJob;
import com.javaboard.repository.outbox.OutboxJobRepository;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Messages to other servers (mails, app pushes) kept in the database (V59 {@code outbox_jobs}) until sent, so a slow
 * or failing mail or push server never holds a request, and nothing is lost when it fails or this server restarts.
 * {@link #add} writes the message in the caller's transaction (a message about something that was rolled back is
 * never sent); after the commit a background thread sends what is due ({@link #work}), and a scheduled task
 * ({@code javaboard.outbox.interval}) sends what is left. A failed message is tried again after 1, 2, 4 and 8 minutes
 * and dropped after {@value #MAX_ATTEMPTS} tries (admin alert {@value #DROPPED_ALERT}). Servers share the queue: a server claims a message first, and a claim
 * older than {@link #CLAIM_FOR} (the server stopped) is taken again. Property {@code javaboard.outbox.async=false}
 * sends in the committing thread (tests).
 */
@Component
public class OutboxQueue implements StatusGauge, DisposableBean {

    static final int MAX_ATTEMPTS = 5;
    /** The admin alert raised when a message is dropped. */
    public static final String DROPPED_ALERT = "SEND_DROPPED";
    static final Duration CLAIM_FOR = Duration.ofMinutes(10);
    private static final int BATCH = 50;
    private static final Logger log = LoggerFactory.getLogger(OutboxQueue.class);

    private final OutboxJobRepository jobs;
    private final ObjectProvider<OutboxHandler> handlerBeans;
    private volatile Map<String, OutboxHandler> handlers;
    private final TransactionTemplate transaction;
    private final AdminAlerts alerts;
    private final TransactionTemplate separate;
    private final ExecutorService sender;
    private final AtomicBoolean again = new AtomicBoolean();

    /** The senders are looked up on first use: they may themselves queue messages (a push sender uses this queue). */
    public OutboxQueue(OutboxJobRepository jobs, ObjectProvider<OutboxHandler> handlers,
                       PlatformTransactionManager transactions, AdminAlerts alerts,
                       @Value("${javaboard.outbox.async:true}") boolean async) {
        this.jobs = jobs;
        this.alerts = alerts;
        this.handlerBeans = handlers;
        this.transaction = new TransactionTemplate(transactions);
        this.separate = new TransactionTemplate(transactions);
        this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.sender = async ? Executors.newSingleThreadExecutor(Thread.ofVirtual().name("outbox-", 0).factory()) : null;
    }

    /** Queues a message (in the caller's transaction, when there is one); it is sent once that commits. */
    public void add(String kind, String payload) {
        if (!handlers().containsKey(kind)) {
            throw new IllegalArgumentException("No sender for " + kind);
        }
        transaction.executeWithoutResult(status -> jobs.save(new OutboxJob(kind, payload)));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    kick();
                }
            });
        } else {
            kick();
        }
    }

    /** Sends what is due now, in the background (one sender thread; a kick while it runs makes it look again). */
    private void kick() {
        if (sender == null) {
            separate.executeWithoutResult(status -> work());
            return;
        }
        if (again.getAndSet(true)) {
            return;
        }
        sender.execute(() -> {
            while (again.getAndSet(false)) {
                try {
                    work();
                } catch (RuntimeException e) {
                    log.warn("Sending queued messages failed: {}", e.toString());
                }
            }
        });
    }

    @JobLabel("보낼 메일·푸시 다시 보내기")
    @Scheduled(fixedDelayString = "${javaboard.outbox.interval:30s}")
    public void work() {
        while (true) {
            var now = Instant.now();
            var due = jobs.findDue(now, now.minus(CLAIM_FOR), Limit.of(BATCH));
            for (var job : due) {
                send(job);
            }
            if (due.size() < BATCH) {
                return;
            }
        }
    }

    private void send(OutboxJob job) {
        var now = Instant.now();
        Integer claimed = transaction.execute(status -> jobs.claim(job.getId(), now, now.minus(CLAIM_FOR)));
        if (claimed == null || claimed == 0) {
            return;
        }
        int attempt = job.getAttempts() + 1;
        var handler = handlers().get(job.getKind());
        try {
            if (handler != null) {
                handler.send(job.getPayload());
            }
            transaction.executeWithoutResult(status -> jobs.deleteJob(job.getId()));
        } catch (RuntimeException e) {
            if (attempt >= MAX_ATTEMPTS) {
                log.warn("Dropping a {} message after {} tries: {}", job.getKind(), attempt, e.getClass().getSimpleName());
                transaction.executeWithoutResult(status -> jobs.deleteJob(job.getId()));
                // One open alert per kind (repeats counted on it): the mail or push server is likely down.
                alerts.raise(DROPPED_ALERT, "outbox:" + job.getKind(), "보내기 포기: " + job.getKind(),
                        MAX_ATTEMPTS + "번 실패해 버렸습니다(" + e.getClass().getSimpleName() + "). 메일·푸시 서버 설정과 앱 로그를 확인하세요.");
            } else {
                log.info("Sending a {} message failed ({}), trying again later", job.getKind(), e.getClass().getSimpleName());
                var next = Instant.now().plus(Duration.ofMinutes(1L << (attempt - 1)));
                transaction.executeWithoutResult(status -> jobs.retryAt(job.getId(), next));
            }
        }
    }

    private Map<String, OutboxHandler> handlers() {
        var known = handlers;
        if (known == null) {
            known = handlerBeans.orderedStream()
                    .collect(Collectors.toUnmodifiableMap(OutboxHandler::kind, Function.identity()));
            handlers = known;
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
        if (sender != null) {
            sender.shutdown();
        }
    }
}
