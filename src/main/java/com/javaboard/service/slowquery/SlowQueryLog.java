package com.javaboard.service.slowquery;

import com.javaboard.config.StatementWatch;
import com.javaboard.domain.slowquery.SlowQuery;
import com.javaboard.domain.slowquery.SlowQueryKind;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.slowquery.SlowQueryRepository;
import com.javaboard.service.attachment.ThumbnailSlots;
import com.javaboard.service.board.BoardPostCounts;
import com.javaboard.service.errorlog.RequestOrigin;
import com.javaboard.service.member.unread.UnreadSettings;
import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.service.modulelog.ModuleLogs;
import com.javaboard.service.searchlimit.SearchRuns;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.DatabaseTimeoutSettings;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.service.system.RunningJob;
import com.javaboard.service.traffic.BusyTimes;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Keeps the statements the database cancelled (statement time limit, lock wait limit) and the ones that took at
 * least {@value #SLOW_KEY} seconds (3; 0 = only cancelled ones) in {@code slow_query_logs}, for the admin screen
 * "느린 쿼리 기록": how long, where it ran (the request's method and path without the query string, the scheduled job,
 * or the server itself) and the signed-in account. The statement's text is kept without values: the application
 * sends placeholders, and quoted texts in a statement are replaced.
 * <p>
 * {@link StatementWatch} tells this bean on the thread that ran the statement, whose transaction may be failing, so a
 * record only goes into memory there (at most {@value #MAX_PENDING}; more are dropped and counted) and is written
 * every {@code javaboard.slow-query.flush-interval} and when the server stops. Those of a module's addresses and jobs
 * are handed to the module ({@link ModuleLogRouter}).
 */
@Component
public class SlowQueryLog implements SiteSettingDefinitions, MemoryQueue, StatementWatch.Listener {

    public static final String SLOW_KEY = "db.slow_query_seconds";
    static final NumberSetting SLOW = new NumberSetting(SLOW_KEY, 5, 0, 600);
    static final int MAX_PENDING = 200;
    static final String SERVER = "서버 내부 작업";
    static final String JOB = "정기 작업: ";
    private static final Logger log = LoggerFactory.getLogger(SlowQueryLog.class);
    private static final Pattern QUOTED = Pattern.compile("'(?:[^']|'')*'");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** {@code module} is null for the site's own statements. */
    private record Pending(SlowQuery query, ModuleLogs module) {
    }

    private final ConcurrentLinkedQueue<Pending> pending = new ConcurrentLinkedQueue<>();
    private final AtomicInteger size = new AtomicInteger();
    private final QueueActivity activity = new QueueActivity();
    private final StatementWatch watch;
    private final SlowQueryRepository queries;
    private final NewTransaction transaction;
    private final ModuleLogRouter modules;
    private final CachedSetting<Integer> slow;

    public SlowQueryLog(StatementWatch watch, SlowQueryRepository queries, NewTransaction transaction,
                        SettingCache settings, ModuleLogRouter modules) {
        this.modules = modules;
        this.watch = watch;
        this.queries = queries;
        this.transaction = transaction;
        this.slow = settings.number(SLOW);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SERVER;
    }

    /**
     * The database's from the mildest to the strictest: recorded, then cancelled while waiting, then cancelled (user decision
     * 2026-12-22); then what is kept and how much runs at once when many come, and what is counted again (2027-01-02).
     */
    @Override
    public List<String> startingOrder() {
        return List.of(SLOW_KEY, DatabaseTimeoutSettings.LOCK_KEY, DatabaseTimeoutSettings.STATEMENT_KEY,
                BusyTimes.CALM_SECONDS_KEY, BusyTimes.BUSY_SECONDS_KEY, SearchRuns.KEY, BusyTimes.BUSY_SEARCHES_KEY,
                ThumbnailSlots.KEY, BoardPostCounts.KEY, UnreadSettings.SYNC_HOURS_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SLOW.definition("느린 쿼리 기준(초): 쿼리 하나가 이보다 오래 걸리면 \"느린 쿼리 기록\"에 남깁니다. DB가 취소한 "
                + "쿼리(시간 제한, 잠금 대기 제한)는 이 값과 상관없이 늘 남습니다. 0이면 취소된 쿼리만 남김",
                "느린 쿼리 기준은 0~600 사이의 정수(초)로 입력하세요."));
    }

    /** Hands the threshold to the watch: at start-up, when saved, and now and then for a site with several servers. */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${javaboard.db.timeout-refresh:1m}", initialDelayString = "${javaboard.db.timeout-refresh:1m}")
    @JobLabel("느린 쿼리 기준 설정 읽기")
    public void apply() {
        watch.watch(this, Duration.ofSeconds(slow.get()));
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onSaved(SiteSettingChangedEvent event) {
        if (SLOW_KEY.equals(event.key())) {
            slow.evict();
            apply();
        }
    }

    @Override
    public void statement(StatementWatch.Outcome outcome, String sql, Duration took) {
        if (size.get() >= MAX_PENDING) {
            activity.dropped(1);
            return;
        }
        // A request has a method; the stand-in some containers and tests leave on a thread has none.
        var request = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes web
                && web.getRequest().getMethod() != null && !web.getRequest().getMethod().isEmpty()
                ? RequestOrigin.of(web.getRequest(), SlowQuery.MAX_ORIGIN - 11, 0) : null;
        var origin = request != null ? request.method() + " " + request.path()
                : RunningJob.label().map(label -> RequestOrigin.cut(JOB + label, SlowQuery.MAX_ORIGIN)).orElse(SERVER);
        pending.add(new Pending(new SlowQuery(SlowQueryKind.valueOf(outcome.name()), took.toMillis(), origin, withoutValues(sql),
                request == null ? null : request.userId(), Instant.now()),
                modules.current().or(() -> RunningJob.type().flatMap(modules::ofJob)).orElse(null)));
        size.incrementAndGet();
    }

    /** The statement on one line, quoted texts replaced by {@code '?'}, cut to the column's length. */
    static String withoutValues(String sql) {
        var text = SPACES.matcher(QUOTED.matcher(sql == null ? "" : sql).replaceAll("'?'")).replaceAll(" ").trim();
        return RequestOrigin.cut(text.isEmpty() ? "-" : text, SlowQuery.MAX_STATEMENT);
    }

    @JobLabel("느린 쿼리 기록 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.slow-query.flush-interval:30s}",
            initialDelayString = "${javaboard.slow-query.flush-interval:30s}")
    public void tick() {
        flush();
    }

    /** Writes every record kept so far; a failed write keeps them for the next time. */
    @PreDestroy
    public synchronized void flush() {
        var batch = new ArrayList<SlowQuery>();
        for (var next = pending.poll(); next != null; next = pending.poll()) {
            if (next.module() == null) {
                batch.add(next.query());
                continue;
            }
            var query = next.query();
            modules.write(next.module(), new ModuleLogRecord(ModuleLogRecord.Kind.SLOW_QUERY, query.getKind().name(),
                    query.getDurationMs() + "ms " + query.getStatement(), true, null, null, query.getOrigin(),
                    query.getUserId(), null, null, 1, query.getCreatedAt()));
            size.decrementAndGet();
        }
        if (batch.isEmpty()) {
            activity.wrote(0);
            return;
        }
        try {
            transaction.run(() -> queries.saveAll(batch));
            size.addAndGet(-batch.size());
            activity.wrote(batch.size());
        } catch (RuntimeException e) {
            batch.forEach(query -> pending.add(new Pending(query, null)));
            activity.failed(e);
            log.warn("Could not write the slow query records, kept for the next time: {}", e.toString());
        }
    }

    @Override
    public QueueStatus queueStatus() {
        return activity.status("느린 쿼리 기록", size.get());
    }
}
