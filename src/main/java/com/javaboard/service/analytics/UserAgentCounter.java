package com.javaboard.service.analytics;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.UserAgentDailyStat;
import com.javaboard.domain.common.Sha256;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.visitor.VisitorAgent;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts site requests per User-Agent and day (storage time zone) in memory, blocked ones too, and adds them to
 * {@code user_agent_daily_stats} every {@code javaboard.agent-stats.flush-interval} and when the server stops, so a
 * request costs no database write. The counts are written in batches of {@code javaboard.agent-stats.batch-size}
 * (default 200) User-Agents, each batch one transaction; a batch that fails is kept for the next time while the
 * other batches are written. A User-Agent is kept as its first {@value #MAX_LENGTH} characters (control
 * characters replaced, "" when none) and its SHA-256. Past {@value #MAX_PENDING} different User-Agents between two
 * writes the rest are counted together as {@value #OTHERS} (so a flood of random User-Agents cannot fill memory).
 * Rows older than site setting {@value #RETENTION_KEY} days are deleted.
 */
@Component
public class UserAgentCounter implements SiteSettingDefinitions, MemoryQueue {

    public static final String RETENTION_KEY = "agent_stats.retention_days";
    public static final String OTHERS = "(그 밖의 User-Agent)";
    static final int MAX_LENGTH = 300;
    static final int MAX_PENDING = 10_000;
    static final int DEFAULT_RETENTION_DAYS = 400;
    static final int MIN_RETENTION_DAYS = 31;
    static final int MAX_RETENTION_DAYS = 3650;
    private static final Logger log = LoggerFactory.getLogger(UserAgentCounter.class);

    private record Key(LocalDate day, String userAgent) {
    }

    private record Counts(long requests, long blocked) {
        Counts plus(Counts other) {
            return new Counts(requests + other.requests, blocked + other.blocked);
        }
    }

    /** A count to write, with its User-Agent's hash. */
    private record Row(Key key, Counts counts, String hash) {
    }

    private final ConcurrentHashMap<Key, Counts> pending = new ConcurrentHashMap<>();
    private final QueueActivity activity = new QueueActivity();
    private final UserAgentDailyStatRepository stats;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final NewTransaction transaction;
    private final CachedSetting<Integer> retentionDays;
    private final boolean scheduled;
    private final int batchSize;

    public UserAgentCounter(UserAgentDailyStatRepository stats, UpdateOrInsert updateOrInsert,
                            StorageTimeZone storageTimeZone, NewTransaction transaction,
                            SiteSettingRepository settings,
                            @Value("${javaboard.agent-stats.settings-cache-ttl:60s}") Duration settingsCacheTtl,
                            @Value("${javaboard.agent-stats.scheduled-flush:true}") boolean scheduled,
                            @Value("${javaboard.agent-stats.batch-size:200}") int batchSize) {
        this.stats = stats;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.transaction = transaction;
        this.retentionDays = new CachedSetting<>(settings, RETENTION_KEY, value -> Optional.of(SiteSettingDefinition
                .clampedNumber(value, MIN_RETENTION_DAYS, MAX_RETENTION_DAYS, DEFAULT_RETENTION_DAYS)),
                DEFAULT_RETENTION_DAYS, settingsCacheTtl);
        this.scheduled = scheduled;
        this.batchSize = Math.max(1, batchSize);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOG;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(RETENTION_KEY, DEFAULT_RETENTION_DAYS, MIN_RETENTION_DAYS,
                MAX_RETENTION_DAYS, "User-Agent 통계(user_agent_daily_stats)를 보관할 날짜 수 (31~3650)",
                "User-Agent 통계 보관 기간은 31~3650일 사이의 정수로 입력하세요."));
    }

    /** Counts one request of {@code userAgent} ({@code null} when it sent none). */
    public void count(String userAgent, boolean blocked) {
        var key = new Key(LocalDate.now(storageTimeZone.zone()), VisitorAgent.forStorage(userAgent, MAX_LENGTH));
        if (pending.size() >= MAX_PENDING && !pending.containsKey(key)) {
            key = new Key(key.day(), OTHERS);
        }
        pending.merge(key, new Counts(1, blocked ? 1 : 0), Counts::plus);
    }

    @JobLabel("User-Agent 통계 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.agent-stats.flush-interval:60s}",
            initialDelayString = "${javaboard.agent-stats.flush-interval:60s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Writes every count kept so far in batches; a failed batch is kept for the next time. */
    @PreDestroy
    public synchronized void flush() {
        var batch = new ArrayList<Row>(batchSize);
        for (var key : List.copyOf(pending.keySet())) {
            var counts = pending.remove(key);
            if (counts == null) {
                continue;
            }
            batch.add(new Row(key, counts, Sha256.hex(key.userAgent())));
            if (batch.size() == batchSize) {
                write(batch);
                batch = new ArrayList<>(batchSize);
            }
        }
        if (!batch.isEmpty()) {
            write(batch);
        } else {
            activity.wrote(0);
        }
    }

    /** User-Agents whose counts are kept, not written yet (one row per User-Agent and day). */
    @Override
    public QueueStatus queueStatus() {
        return activity.status("User-Agent 통계", pending.size());
    }

    private void write(List<Row> batch) {
        try {
            updateOrInsert.applyAll(batch,
                    row -> stats.addCounts(row.key().day(), row.hash(), row.counts().requests(), row.counts().blocked()),
                    row -> new UserAgentDailyStat(row.key().day(), row.hash(), row.key().userAgent(),
                            row.counts().requests(), row.counts().blocked()));
            activity.wrote(batch.size());
        } catch (RuntimeException e) {
            batch.forEach(row -> pending.merge(row.key(), row.counts(), Counts::plus));
            activity.failed(e);
            log.warn("Could not write {} User-Agent statistics, kept for the next time: {}", batch.size(), e.toString());
        }
    }

    /** Deletes the days older than the retention period. */
    @JobLabel("오래된 User-Agent 통계 지우기")
    @Scheduled(fixedDelayString = "${javaboard.agent-stats.cleanup-interval:6h}")
    public void removeOldDays() {
        var before = LocalDate.now(storageTimeZone.zone()).minusDays(retentionDays.get());
        transaction.run(() -> stats.deleteBefore(before));
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (RETENTION_KEY.equals(event.key())) {
            retentionDays.evict();
        }
    }
}
