package com.javaboard.service.mcp;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.mcp.McpUsage;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.mcp.McpUsageRepository;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * MCP calls a month by member or visitor address and board ({@link McpUsage}), counted in memory and added to
 * {@code mcp_usage} every {@code javaboard.mcp.usage-flush-seconds} (10) and when the server stops: one UPDATE per
 * key that was called (an INSERT the first time in a month), all in one transaction, so a call costs no write of its
 * own. Counts not yet written are lost if the server dies; at most {@value #MAX_KEYS} keys wait (more are dropped and
 * shown on the system status screen).
 */
@Component
public class McpUsageCounter implements MemoryQueue {

    static final int MAX_KEYS = 100_000;
    private static final Logger log = LoggerFactory.getLogger(McpUsageCounter.class);

    /** A member ({@code userId}) or a visitor ({@code ipAddress}) on a board in a month. */
    record Key(LocalDate month, Long userId, String ipAddress, long boardId) {
    }

    private final McpUsageRepository usage;
    private final MemberLookup members;
    private final NewTransaction transaction;
    private final StorageTimeZone storageTimeZone;
    private final int flushSeconds;
    private final boolean scheduled;
    private final ConcurrentHashMap<Key, LongAdder> pending = new ConcurrentHashMap<>();
    private final QueueActivity activity = new QueueActivity();
    private volatile Instant lastFlush = Instant.now();

    public McpUsageCounter(McpUsageRepository usage, NewTransaction transaction, StorageTimeZone storageTimeZone,
                           MemberLookup members,
                           @Value("${javaboard.mcp.usage-flush-seconds:10}") int flushSeconds,
                           @Value("${javaboard.mcp.scheduled-flush:true}") boolean scheduled) {
        this.usage = usage;
        this.members = members;
        this.transaction = transaction;
        this.storageTimeZone = storageTimeZone;
        this.flushSeconds = flushSeconds;
        this.scheduled = scheduled;
    }

    /** One call by a member ({@code userId}) or a visitor ({@code ipAddress}) on a board ({@code null}: none). */
    public void count(Long userId, String ipAddress, Long boardId) {
        var key = new Key(LocalDate.now(storageTimeZone.zone()).withDayOfMonth(1), userId,
                userId == null ? ipAddress : null, boardId == null ? McpUsage.NO_BOARD : boardId);
        var adder = pending.get(key);
        if (adder == null) {
            if (pending.size() >= MAX_KEYS) {
                activity.dropped(1);
                return;
            }
            adder = pending.computeIfAbsent(key, ignored -> new LongAdder());
        }
        adder.increment();
    }

    @JobLabel("MCP 호출 통계 쓰기")
    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    public void tick() {
        if (scheduled && Duration.between(lastFlush, Instant.now()).toSeconds() >= flushSeconds) {
            flush();
        }
    }

    /** Writes every count kept so far. */
    @PreDestroy
    public synchronized void flush() {
        lastFlush = Instant.now();
        var batch = new HashMap<Key, Long>();
        for (var key : pending.keySet()) {
            var adder = pending.remove(key);
            if (adder != null && adder.sum() > 0) {
                batch.put(key, adder.sum());
            }
        }
        if (batch.isEmpty()) {
            return;
        }
        try {
            transaction.run(() -> batch.forEach(this::add));
            activity.wrote(batch.size());
        } catch (RuntimeException exception) {
            batch.forEach((key, calls) -> pending.computeIfAbsent(key, ignored -> new LongAdder()).add(calls));
            activity.failed(exception);
            log.warn("Could not write MCP call statistics, kept for the next batch: {}", exception.toString());
        }
    }

    private void add(Key key, long calls) {
        var now = Instant.now();
        int updated = key.userId() != null
                ? usage.addMember(key.month(), key.userId(), key.boardId(), calls, now)
                : usage.addAddress(key.month(), key.ipAddress(), key.boardId(), calls, now);
        // A member who withdrew (or was purged) since the call gets no new row: a purge must not find it again.
        if (updated == 0 && (key.userId() == null || members.lockMember(key.userId()))) {
            usage.save(new McpUsage(key.month(), key.userId(), key.ipAddress(), key.boardId(), calls));
        }
    }

    @Override
    public QueueStatus queueStatus() {
        return activity.status("MCP 호출 통계", pending.size());
    }
}
