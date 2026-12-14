package com.javaboard.service.search;

import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.search.DailySearchStat;
import com.javaboard.domain.search.SearchLog;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.search.SiteSearch;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.search.DailySearchStatRepository;
import com.javaboard.repository.search.SearchLogRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.visitor.SeenToday;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.Optional;

/**
 * Records board searches for the search statistics: every search (first page only, robots never) as a
 * {@code search_logs} row kept {@value #RETENTION_KEY} days, and the keyword once per person, day and board in
 * {@code daily_search_stats} (author searches only in the log). Nothing identifies the person; a person is told
 * apart only in this server's memory for the day ({@link VisitorIdentity}). The search page never waits for this:
 * searches go to a bounded queue in memory ({@code javaboard.search.queue-size}, 10,000; past it they are dropped) and
 * are written in batches of {@value #BATCH} every {@code javaboard.search.flush-interval} (5s) and when the server
 * stops; a batch that fails is tried again the next time. A sudden stop loses the searches not yet written.
 */
@Service
public class BoardSearchLogs implements SiteSettingDefinitions, MemoryQueue {

    public static final String RETENTION_KEY = "search.log_retention_days";
    /** The board id and field kept for a site search ({@code /search}); no board has id 0. */
    public static final long SITE_BOARD_ID = 0L;
    public static final String SITE_FIELD = "SITE";
    static final int DEFAULT_RETENTION_DAYS = 90;
    static final int MIN_RETENTION_DAYS = 1;
    static final int MAX_RETENTION_DAYS = 3650;
    private static final int MAX_REMEMBERED = 200_000;
    static final int BATCH = 200;
    private static final Logger log = LoggerFactory.getLogger(BoardSearchLogs.class);

    private final SearchLogRepository logs;
    private final DailySearchStatRepository stats;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final NewTransaction transaction;
    private final CachedSetting<Integer> retentionDays;
    private final SeenToday counted = new SeenToday(MAX_REMEMBERED);
    private final BlockingQueue<SearchLog> queue;
    private final ConcurrentHashMap<StatKey, Long> people = new ConcurrentHashMap<>();
    private final boolean scheduled;
    private final AtomicLong dropped = new AtomicLong();
    private final QueueActivity activity = new QueueActivity();

    /** A keyword of a day and board in {@code daily_search_stats}. */
    private record StatKey(LocalDate day, Long boardId, String keyword) {
    }

    public BoardSearchLogs(SearchLogRepository logs, DailySearchStatRepository stats, UpdateOrInsert updateOrInsert,
                           StorageTimeZone storageTimeZone, NewTransaction transaction,
                           SiteSettingRepository settings,
                           @Value("${javaboard.search.settings-cache-ttl:60s}") Duration settingsCacheTtl,
                           @Value("${javaboard.search.queue-size:10000}") int queueSize,
                           @Value("${javaboard.search.scheduled-flush:true}") boolean scheduled) {
        this.queue = new ArrayBlockingQueue<>(Math.max(1, queueSize));
        this.scheduled = scheduled;
        this.logs = logs;
        this.stats = stats;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.transaction = transaction;
        this.retentionDays = new CachedSetting<>(settings, RETENTION_KEY, value -> Optional.of(SiteSettingDefinition
                .clampedNumber(value, MIN_RETENTION_DAYS, MAX_RETENTION_DAYS, DEFAULT_RETENTION_DAYS)),
                DEFAULT_RETENTION_DAYS, settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return "방문자·검색";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(RETENTION_KEY, DEFAULT_RETENTION_DAYS, MIN_RETENTION_DAYS,
                MAX_RETENTION_DAYS, "게시판 검색 기록(search_logs)을 보관할 날짜 수 (1~3650, 날짜별 검색어 집계는 계속 보관)",
                "검색 기록 보관 기간은 1~3650일 사이의 정수로 입력하세요."));
    }

    public int retentionDays() {
        return retentionDays.get();
    }

    /**
     * Records a search shown on page {@code page} of a board list with the {@code results} it found; nothing for page
     * 2 onwards or no search.
     */
    public void record(Long boardId, ArticleSearch search, int page, long results, HttpServletRequest request,
                       Authentication authentication) {
        if (!search.active() || page > 1) {
            return;
        }
        save(boardId, search.field().name(), search.query(), search.field() != ArticleSearch.Field.AUTHOR, results, request,
                authentication);
    }

    /**
     * Records a site search once: its first page in the default order over all boards (not the board tabs, other
     * pages or orders of the same search), as board {@value #SITE_BOARD_ID}.
     */
    public void recordSite(SiteSearch search, int page, long results, HttpServletRequest request,
                           Authentication authentication) {
        if (!search.active() || page > 1 || search.board() != null || search.sort() != SiteSearch.Sort.RELEVANCE) {
            return;
        }
        save(SITE_BOARD_ID, SITE_FIELD, search.query(), true, results, request, authentication);
    }

    private void save(Long boardId, String field, String query, boolean countKeyword, long results,
                      HttpServletRequest request, Authentication authentication) {
        VisitorIdentity.of(request, authentication).ifPresent(visitor -> {
            if (!queue.offer(new SearchLog(boardId, field, query, visitor.member(), results))) {
                dropped.incrementAndGet();
                return;
            }
            if (countKeyword) {
                count(boardId, SearchKeywords.statKey(query), visitor);
            }
        });
    }

    private void count(Long boardId, String keyword, VisitorIdentity visitor) {
        var today = LocalDate.now(storageTimeZone.zone());
        var seen = visitor.key() + "|" + boardId + "|" + keyword;
        if (counted.contains(today, seen)) {
            return;
        }
        counted.remember(today, seen);
        people.merge(new StatKey(today, boardId, keyword), 1L, Long::sum);
    }

    @JobLabel("검색 기록·검색어 집계 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.search.flush-interval:5s}",
            initialDelayString = "${javaboard.search.flush-interval:5s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Writes the searches and keyword counts kept so far, in batches; a failed batch is kept for the next time. */
    @PreDestroy
    public synchronized void flush() {
        var lost = dropped.getAndSet(0);
        if (lost > 0) {
            activity.dropped(lost);
            log.warn("{} searches were not recorded: the queue was full", lost);
        }
        boolean failed = false;
        var batch = new ArrayList<SearchLog>(BATCH);
        while (queue.drainTo(batch, BATCH) > 0) {
            var rows = List.copyOf(batch);
            batch.clear();
            try {
                transaction.run(() -> logs.saveAll(rows));
                activity.wrote(rows.size());
            } catch (RuntimeException e) {
                rows.forEach(queue::offer);
                activity.failed(e);
                failed = true;
                log.warn("Could not record {} searches, kept for the next time: {}", rows.size(), e.toString());
                break;
            }
        }
        var keys = List.copyOf(people.keySet());
        for (int from = 0; from < keys.size(); from += BATCH) {
            var counts = new ArrayList<Map.Entry<StatKey, Long>>();
            for (var key : keys.subList(from, Math.min(keys.size(), from + BATCH))) {
                var count = people.remove(key);
                if (count != null) {
                    counts.add(Map.entry(key, count));
                }
            }
            try {
                updateOrInsert.applyAll(counts,
                        entry -> stats.add(entry.getKey().day(), entry.getKey().boardId(), entry.getKey().keyword(),
                                entry.getValue()),
                        entry -> new DailySearchStat(entry.getKey().day(), entry.getKey().boardId(),
                                entry.getKey().keyword(), entry.getValue()));
                activity.wrote(counts.size());
            } catch (RuntimeException e) {
                counts.forEach(entry -> people.merge(entry.getKey(), entry.getValue(), Long::sum));
                activity.failed(e);
                failed = true;
                log.warn("Could not write {} search keyword counts, kept for the next time: {}", counts.size(),
                        e.toString());
            }
        }
        if (!failed) {
            activity.wrote(0);
        }
    }

    /** Searches and keyword counts kept, not written yet; dropped counts searches lost to a full queue. */
    @Override
    public QueueStatus queueStatus() {
        return activity.status("검색 기록·검색어 집계", queue.size() + people.size());
    }

    /** Deletes search rows older than the retention period (the daily keyword counts stay). */
    @JobLabel("오래된 검색 기록 지우기")
    @Scheduled(fixedDelayString = "${javaboard.search.cleanup-interval:6h}")
    public void removeOldLogs() {
        var before = Instant.now().minus(Duration.ofDays(retentionDays()));
        transaction.run(() -> logs.deleteBefore(before));
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (RETENTION_KEY.equals(event.key())) {
            retentionDays.evict();
        }
    }
}
