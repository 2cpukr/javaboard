package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.UserAgentIpStat;
import com.javaboard.domain.common.Sha256;
import com.javaboard.repository.analytics.UserAgentIpStatRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.PeriodSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.service.visitor.VisitorAgent;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Map;

/**
 * Counts the site requests per User-Agent, address and day, next to {@link UserAgentCounter} and written the same way
 * ({@code user_agent_ip_stats}); visitors' browsers too, so that a scraper posing as one can be found (user decision
 * 2026-12-26). Only how many and when: not what was asked for, nor who was signed in. Past {@value #MAX_PENDING} different ones between two writes new ones are not counted, so a flood of made-up
 * User-Agents cannot fill memory. Rows older than site setting {@value #RETENTION_KEY} are deleted.
 */
@Component
public class UserAgentAddressCounter implements SiteSettingDefinitions, MemoryQueue {

    public static final String RETENTION_KEY = "agent_stats.ip_retention_days";
    static final int MAX_PENDING = 20_000;
    private static final PeriodSetting RETENTION = new PeriodSetting(RETENTION_KEY, Period.ofDays(90), 30, 400);

    private record Key(LocalDate day, String userAgent, String ipAddress) {
    }

    private record Counts(long requests, long blocked, Instant first, Instant last) {
        Counts plus(Counts later) {
            return new Counts(requests + later.requests, blocked + later.blocked, first, later.last);
        }
    }

    /** A count to write, with its User-Agent's hash. */
    private record Row(Key key, Counts counts, String hash) {
    }

    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<Key, Counts> pending;
    private final UserAgentIpStatRepository stats;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final NewTransaction transaction;
    private final CachedSetting<Period> retention;
    private final boolean scheduled;

    public UserAgentAddressCounter(UserAgentIpStatRepository stats, UpdateOrInsert updateOrInsert,
                                   StorageTimeZone storageTimeZone, NewTransaction transaction, SettingCache settings,
                                   @Value("${javaboard.agent-stats.scheduled-flush:true}") boolean scheduled,
                                   @Value("${javaboard.agent-stats.batch-size:200}") int batchSize) {
        this.stats = stats;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.transaction = transaction;
        this.retention = settings.period(RETENTION);
        this.scheduled = scheduled;
        this.pending = new PendingCounts<>("User-Agent addresses", batchSize, PendingCounts.AfterFailure.GO_ON, Counts::plus,
                activity, this::write);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.KEEPING;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(RETENTION.definition("User-Agent마다 어떤 IP에서 왔는지(방문자 모두, 날마다 IP와 요청 수)를 보관할 기간 (30일~400일, 바꾸면 개인정보처리방침의 기간도 맞출 것)",
                "User-Agent별 IP의 보관 기간은 30일~400일 사이의 정수로 입력하세요."));
    }

    /** Counts one request of {@code userAgent} ({@code null} when it sent none) from the address. */
    public void count(String userAgent, String ipAddress, boolean blocked) {
        if (ipAddress == null || ipAddress.length() > UserAgentIpStat.MAX_ADDRESS) {
            return;
        }
        var key = new Key(LocalDate.now(storageTimeZone.zone()),
                VisitorAgent.forStorage(userAgent, UserAgentCounter.MAX_LENGTH), ipAddress);
        if (!pending.hasRoom(key, MAX_PENDING)) {
            activity.dropped(1);
            return;
        }
        var now = Instant.now();
        pending.add(key, new Counts(1, blocked ? 1 : 0, now, now));
    }

    @JobLabel("User-Agent별 IP 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.agent-stats.flush-interval:60s}",
            initialDelayString = "${javaboard.agent-stats.flush-interval:60s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Writes every count kept so far in batches; a failed batch is kept for the next time. */
    @PreDestroy
    public void flush() {
        pending.flush();
    }

    @Override
    public QueueStatus queueStatus() {
        return activity.status("User-Agent별 IP", pending.size());
    }

    private long write(Map<Key, Counts> batch) {
        var rows = batch.entrySet().stream()
                .map(entry -> new Row(entry.getKey(), entry.getValue(), Sha256.hex(entry.getKey().userAgent()))).toList();
        updateOrInsert.applyAll(rows,
                row -> stats.addCounts(row.hash(), row.key().day(), row.key().ipAddress(), row.counts().requests(),
                        row.counts().blocked(), row.counts().last()),
                row -> new UserAgentIpStat(row.key().day(), row.hash(), row.key().ipAddress(), row.counts().requests(),
                        row.counts().blocked(), row.counts().first(), row.counts().last()));
        return rows.size();
    }

    /** Deletes the days older than the retention period. */
    @JobLabel("오래된 User-Agent별 IP 지우기")
    @Scheduled(fixedDelayString = "${javaboard.agent-stats.cleanup-interval:6h}")
    public void removeOldDays() {
        var before = LocalDate.now(storageTimeZone.zone()).minus(retention.get());
        transaction.run(() -> stats.deleteBefore(before));
    }
}
