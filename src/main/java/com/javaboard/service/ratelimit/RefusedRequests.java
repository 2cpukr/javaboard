package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How many requests a throttling record's client was refused while it was held off, and what sent them. Counted in memory
 * (each server its own records) and added to the record every {@code javaboard.rate-limit.flush-interval}, when the
 * screen is opened and when the server stops, so a flood costs no write per request.
 */
@Component
public class RefusedRequests implements MemoryQueue {

    static final int MAX_TRACKED = 10_000;
    /** Different senders told apart at one address; more change nothing on the screen. */
    private static final int MAX_AGENTS = 5;

    /** A client held off by the limits of one place; one the site's page limit and its 404 limit share. */
    private record Client(RateLimitArea place, Long userId, String ipAddress) {

        static Client of(RateLimitArea area, String ipAddress, Long userId) {
            return new Client(area == RateLimitArea.WEB_NOT_FOUND ? RateLimitArea.WEB : area, userId,
                    userId == null ? ipAddress : null);
        }
    }

    /** The record of a client held off until {@code until}, with the senders seen so far. */
    private record Held(long id, Instant createdAt, Instant until, List<RequestAgent> agents) {

        Held with(RequestAgent agent) {
            if (agents.contains(agent) || agents.size() >= MAX_AGENTS) {
                return this;
            }
            var more = new ArrayList<>(agents);
            more.add(agent);
            return new Held(id, createdAt, until, List.copyOf(more));
        }
    }

    private record RecordKey(long id, Instant createdAt) {
    }

    private record Refused(long count, AgentKind kind, String name) {

        Refused plus(Refused later) {
            return new Refused(count + later.count, later.kind, later.name);
        }
    }

    private final Map<Client, Held> held = new ConcurrentHashMap<>();
    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<RecordKey, Refused> pending = new PendingCounts<>("refused request counts", 100,
            PendingCounts.AfterFailure.STOP, Refused::plus, activity, this::write);
    private final RateLimitLogRepository logs;
    private final NewTransaction transaction;
    private final boolean scheduled;

    public RefusedRequests(RateLimitLogRepository logs, NewTransaction transaction,
                           @Value("${javaboard.rate-limit.scheduled-flush:true}") boolean scheduled) {
        this.logs = logs;
        this.transaction = transaction;
        this.scheduled = scheduled;
    }

    /** The client of {@code record}, just saved, is held off from now on. */
    void start(RateLimitLog record, RequestAgent agent) {
        if (!record.getBlockedUntil().isAfter(record.getCreatedAt())) {
            return;
        }
        if (held.size() >= MAX_TRACKED) {
            forgetEnded();
        }
        if (held.size() < MAX_TRACKED) {
            held.put(Client.of(record.getArea(), record.getIpAddress(), record.getUserId()),
                    new Held(record.getId(), record.getCreatedAt(), record.getBlockedUntil(), List.of(agent)));
        }
    }

    /** One request of a client held off by {@code area} was refused; nothing when it has no record. */
    void add(RateLimitArea area, String ipAddress, Long userId, String userAgent) {
        var client = Client.of(area, ipAddress, userId);
        if (held.get(client) == null) {
            return;
        }
        var agent = RequestAgent.of(userAgent);
        var record = held.computeIfPresent(client, (key, current) -> current.with(agent));
        if (record != null) {
            var sender = RequestAgent.together(record.agents());
            pending.add(new RecordKey(record.id(), record.createdAt()), new Refused(1, sender.kind(), sender.name()));
        }
    }

    @JobLabel("스로틀링으로 거절한 요청 수 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.rate-limit.flush-interval:30s}",
            initialDelayString = "${javaboard.rate-limit.flush-interval:30s}")
    public void tick() {
        forgetEnded();
        if (scheduled) {
            flush();
        }
    }

    /** Writes what was counted so far. */
    @PreDestroy
    public void flush() {
        pending.flush();
    }

    /** A little after the end, for a request refused in the last moment. */
    private void forgetEnded() {
        var now = Instant.now().minus(Duration.ofSeconds(5));
        held.values().removeIf(record -> record.until().isBefore(now));
    }

    private long write(Map<RecordKey, Refused> records) {
        transaction.run(() -> records.forEach((record, refused) ->
                logs.addRefused(record.id(), record.createdAt(), refused.count(), refused.kind(), refused.name())));
        return records.size();
    }

    @Override
    public QueueStatus queueStatus() {
        return activity.status("스로틀링으로 거절한 요청 수", pending.size());
    }
}
