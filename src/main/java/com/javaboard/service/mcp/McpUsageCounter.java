package com.javaboard.service.mcp;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.mcp.McpUsage;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.mcp.McpUsageRepository;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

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

    /** A member ({@code userId}) or a visitor ({@code ipAddress}) on a board in a month. */
    record Key(LocalDate month, Long userId, String ipAddress, long boardId) {
    }

    private final McpUsageRepository usage;
    private final MemberLookup members;
    private final NewTransaction transaction;
    private final StorageTimeZone storageTimeZone;
    private final int flushSeconds;
    private final boolean scheduled;
    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<Key, Long> pending = new PendingCounts<>("MCP call statistics", Integer.MAX_VALUE,
            PendingCounts.AfterFailure.STOP, Long::sum, activity, this::write);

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
        if (!pending.hasRoom(key, MAX_KEYS)) {
            activity.dropped(1);
            return;
        }
        pending.add(key, 1L);
    }

    @JobLabel("MCP 호출 통계 쓰기")
    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    public void tick() {
        if (scheduled) {
            pending.flushEvery(flushSeconds);
        }
    }

    /** Writes every count kept so far. */
    @PreDestroy
    public void flush() {
        pending.flush();
    }

    private long write(Map<Key, Long> batch) {
        transaction.run(() -> batch.forEach(this::add));
        return batch.size();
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
