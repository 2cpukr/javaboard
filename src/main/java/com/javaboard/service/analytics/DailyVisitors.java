package com.javaboard.service.analytics;

import com.javaboard.service.common.KeptValue;
import com.javaboard.service.presence.AppScreen;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.DailyVisitStat;
import com.javaboard.repository.analytics.DailyVisitStatRepository;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.visitor.AppPlatform;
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
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Daily visitors (gnuboard's 방문자 통계, roughly): each person counts once a day, on their first site page of the day
 * or first use of the member app (a member by account, so once for both; a guest by IP address and browser or app;
 * robots never). Days are dates of the storage time zone.
 * This server remembers who it already counted today, so later page requests write nothing. A new visitor's
 * {@code visit_logs} row is written at once (it keeps other servers from counting them again), but the day's totals
 * are added up in memory and written every {@code javaboard.visit.flush-interval} (default 10s) and when the server
 * stops; a failed write keeps them for the next time. Administrators may show
 * today's and this month's numbers in the site sidebar ({@value #SIDEBAR_KEY}).
 */
@Service
public class DailyVisitors implements SiteSettingDefinitions, MemoryQueue {

    public static final String SIDEBAR_KEY = "visit.show_in_sidebar";
    /** How long the per-visitor rows are kept (only to count each person once a day); the daily totals stay. */
    static final int LOG_RETENTION_DAYS = 31;
    /** Beyond this many visitors a day, this server stops remembering them and lets the database tell. */
    private static final int MAX_REMEMBERED = 200_000;
    private static final Logger log = LoggerFactory.getLogger(DailyVisitors.class);
    private static final SiteSettingDefinition SIDEBAR = SiteSettingDefinition.bool(SIDEBAR_KEY, false,
            "공개 화면 사이드바에 오늘·이번 달 방문자 수를 보여 줄지 (관리자 > 방문자 통계 화면에서 변경)");

    private final VisitRecorder recorder;
    private final AppUseCounter appUse;
    private final DailyVisitStatRepository stats;
    private final StorageTimeZone storageTimeZone;
    private final CachedSetting<Boolean> showInSidebar;
    private final KeptValue<SidebarCounts> sidebarCounts;
    private final SeenToday counted = new SeenToday(MAX_REMEMBERED);
    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<LocalDate, Visitors> pending = new PendingCounts<>("days of visitors", 1,
            PendingCounts.AfterFailure.GO_ON, Visitors::plus, activity, this::write);
    private final UpdateOrInsert updateOrInsert;
    private final boolean scheduled;

    /** New visitors of a day not yet written, of them {@code members} members. */
    private record Visitors(long visitors, long members) {
        Visitors plus(Visitors other) {
            return new Visitors(visitors + other.visitors, members + other.members);
        }
    }

    /** Today's and this month's visitors, as the sidebar shows them. */
    public record SidebarCounts(long today, long month) {
    }

    public DailyVisitors(VisitRecorder recorder, AppUseCounter appUse, DailyVisitStatRepository stats, StorageTimeZone storageTimeZone,
                         SettingCache settings, UpdateOrInsert updateOrInsert,
                         @Value("${javaboard.visit.count-cache:10s}") Duration countCache,
                         @Value("${javaboard.visit.scheduled-flush:true}") boolean scheduled) {
        this.recorder = recorder;
        this.appUse = appUse;
        this.updateOrInsert = updateOrInsert;
        this.scheduled = scheduled;
        this.sidebarCounts = new KeptValue<>(countCache);
        this.stats = stats;
        this.storageTimeZone = storageTimeZone;
        this.showInSidebar = settings.flag(SIDEBAR);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public String settingsPage() {
        return "/admin/visit-stats";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SIDEBAR);
    }

    public LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    /** Counts the visitor of this site page request once a day. A database error never breaks the page. */
    public void visit(HttpServletRequest request, Authentication authentication) {
        VisitorIdentity.of(request, authentication).ifPresent(this::count);
    }

    /**
     * Counts the person of this request of the member app once a day, together with their site pages,
     * and for the app statistics ({@link AppUseCounter}) the platform they use and the screen they open. Someone not
     * signed in counts only by opening a screen: a member's app renews its sign-in without saying who it is, and would
     * be a guest too.
     */
    public void visitApp(HttpServletRequest request, Authentication authentication, AppPlatform platform) {
        appUse.view(request, platform);
        VisitorIdentity.of(request, authentication)
                .filter(visitor -> visitor.member() || AppScreen.opened(request) != null)
                .ifPresent(visitor -> {
                    count(visitor);
                    appUse.visitor(visitor, platform);
                });
    }

    /** The app asks for several things at once when it starts, so the key is taken before the row is written. */
    private void count(VisitorIdentity visitor) {
        var today = today();
        if (!counted.take(today, visitor.key())) {
            return;
        }
        try {
            if (recorder.record(today, visitor)) {
                pending.add(today, new Visitors(1, visitor.member() ? 1 : 0));
            }
        } catch (RuntimeException e) {
            counted.forget(today, visitor.key());
            activity.failed(e);
            log.warn("Could not count a daily visitor: {}", e.toString());
        }
    }

    public boolean shownInSidebar() {
        return showInSidebar.get();
    }

    /**
     * Today's and this month's visitors when administrators show them in the sidebar (read at most every
     * {@code javaboard.visit.count-cache}); empty otherwise.
     */
    @Transactional(readOnly = true)
    public Optional<SidebarCounts> sidebarCounts() {
        return shownInSidebar() ? Optional.of(sidebarCounts.get(this::readCounts)) : Optional.empty();
    }

    private SidebarCounts readCounts() {
        var today = today();
        var monthStart = today.withDayOfMonth(1);
        return new SidebarCounts(stats.sumBetween(today, today) + pendingBetween(today, today),
                stats.sumBetween(monthStart, today) + pendingBetween(monthStart, today));
    }

    /** This server's visitors of the days from {@code from} to {@code to} not yet written. */
    private long pendingBetween(LocalDate from, LocalDate to) {
        return pending.waiting().entrySet().stream()
                .filter(day -> !day.getKey().isBefore(from) && !day.getKey().isAfter(to))
                .mapToLong(day -> day.getValue().visitors()).sum();
    }

    @JobLabel("하루 방문자 수 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.visit.flush-interval:10s}",
            initialDelayString = "${javaboard.visit.flush-interval:10s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Adds the visitors counted so far to their days' rows; a failed write keeps them for the next time. */
    @PreDestroy
    public void flush() {
        pending.flush();
    }

    private long write(Map<LocalDate, Visitors> days) {
        days.forEach((day, visitors) -> updateOrInsert.apply(
                () -> stats.addVisitors(day, visitors.visitors(), visitors.members(), Instant.now()),
                () -> new DailyVisitStat(day, visitors.visitors(), visitors.members())));
        return days.values().stream().mapToLong(Visitors::visitors).sum();
    }

    /** New visitors counted here and not yet added to the day's total (a failure may also be a visitor's row). */
    @Override
    public QueueStatus queueStatus() {
        return activity.status("하루 방문자 수", pending.waiting().values().stream().mapToLong(Visitors::visitors).sum());
    }

    /** Drops the per-visitor rows older than {@value #LOG_RETENTION_DAYS} days (the daily totals stay). */
    @JobLabel("오래된 방문자 기록 지우기")
    @Scheduled(fixedDelayString = "${javaboard.visit.cleanup-interval:6h}")
    public void removeOldLogs() {
        recorder.removeLogsBefore(today().minusDays(LOG_RETENTION_DAYS));
    }
}
