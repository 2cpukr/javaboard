package com.javaboard.service.traffic;

import com.javaboard.config.SpareConnections;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.StatusGauge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/**
 * What the site does by itself when more people come than its database can serve (user decision 2026-12-26). It is busy
 * while requests keep waiting for a database connection ({@link SpareConnections}); then visitors are shown older copies
 * of the boards ({@code service/board/VisitorCache}) and fewer searches run at once
 * ({@code service/searchlimit/SearchRuns}) and new visitors may have to show they are people first
 * ({@code security/turnstile/TurnstileGate}), so that reading and writing posts go on. How much is up to the site settings.
 */
@Component
public class BusyTimes implements SiteSettingDefinitions, StatusGauge {

    public static final String CALM_SECONDS_KEY = "traffic.visitor_cache_seconds";
    public static final String BUSY_SECONDS_KEY = "traffic.busy_visitor_cache_seconds";
    public static final String BUSY_SEARCHES_KEY = "traffic.busy_concurrent_searches";
    private static final Logger log = LoggerFactory.getLogger(BusyTimes.class);
    private static final NumberSetting CALM_SECONDS = new NumberSetting(CALM_SECONDS_KEY, 5, 0, 60);
    private static final NumberSetting BUSY_SECONDS = new NumberSetting(BUSY_SECONDS_KEY, 60, 0, 600);
    private static final NumberSetting BUSY_SEARCHES = new NumberSetting(BUSY_SEARCHES_KEY, 1, 0, 100);

    private final DataSource dataSource;
    private final CachedSetting<Integer> calmSeconds;
    private final CachedSetting<Integer> busySeconds;
    private final CachedSetting<Integer> busySearches;
    private final AtomicBoolean told = new AtomicBoolean();

    public BusyTimes(DataSource dataSource, SettingCache settings) {
        this.dataSource = dataSource;
        this.calmSeconds = settings.number(CALM_SECONDS);
        this.busySeconds = settings.number(BUSY_SECONDS);
        this.busySearches = settings.number(BUSY_SEARCHES);
    }

    /** Whether requests have been waiting for a database connection for a while (from memory, no query). */
    public boolean busy() {
        boolean busy = pressed();
        if (told.compareAndSet(!busy, busy)) {
            log.info(busy ? "Busy: requests wait for a database connection. Visitors see older copies, fewer searches run."
                    : "No longer busy: visitors' copies and searches are back to normal.");
        }
        return busy;
    }

    /**
     * Whether the site was busy at some moment of the last {@code lately}, for what must not go on and off with
     * {@link #busy()}: turning bots away ends the rush, and letting them in again at once would start it anew.
     */
    public boolean busyWithin(Duration lately) {
        return ask(pool -> pool.pressedWithin(lately));
    }

    private boolean pressed() {
        return ask(SpareConnections.InTurn::pressed);
    }

    private boolean ask(Predicate<SpareConnections.InTurn> question) {
        try {
            return question.test(dataSource.unwrap(SpareConnections.InTurn.class));
        } catch (SQLException notThePool) {
            return false;
        }
    }

    /** How old a copy visitors may be shown now. */
    public Duration visitorCopyAge() {
        return busy() ? longestCopyAge() : Duration.ofSeconds(calmSeconds.get());
    }

    /** How old a copy of a page that many members see alike may be ({@code service/board/RecentPages}), busy or not. */
    public Duration memberCopyAge() {
        return Duration.ofSeconds(calmSeconds.get());
    }

    /** How old one may ever be: what is kept now may be shown when the site gets busy. */
    public Duration longestCopyAge() {
        return Duration.ofSeconds(Math.max(calmSeconds.get(), busySeconds.get()));
    }

    /** How many searches may run at once now, where {@code usual} may otherwise (0: no limit). */
    public int searches(int usual) {
        int most = busySearches.get();
        return most == 0 || !busy() ? usual : usual == 0 ? most : Math.min(usual, most);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(CALM_SECONDS.definition(
                        "평소에 비회원에게 보이는 목록·글·댓글을 서버가 몇 초 동안 기억해 다시 보여 줄지 (0~60, 0이면 매번 DB에서 읽음)",
                        "평소 비회원 화면을 기억하는 시간은 0~60 사이의 정수로 입력하세요."),
                BUSY_SECONDS.definition(
                        "바쁠 때(요청이 DB 연결을 계속 기다릴 때) 비회원에게 몇 초 전 화면까지 보여 줄지 (0~600, 평소보다 짧으면 평소 시간을 씀). "
                                + "길수록 DB가 쉬지만 지우거나 고친 글이 비회원에게 그만큼 더 보임",
                        "바쁠 때 비회원 화면을 기억하는 시간은 0~600 사이의 정수로 입력하세요."),
                BUSY_SEARCHES.definition(
                        "바쁠 때 동시에 돌릴 검색 수 (0~100, 0이면 줄이지 않음). 회원의 검색이 먼저이고, 한가해지면 search.concurrent_limit으로 돌아감",
                        "바쁠 때 동시 검색 수는 0~100 사이의 정수로 입력하세요."));
    }

    @Override
    public List<Reading> readings() {
        boolean busy = busy();
        return List.of(new Reading("트래픽 대응", busy ? "바쁨: 비회원 화면을 더 오래 기억하고 검색을 줄이는 중" : "평소",
                "요청이 DB 연결을 계속 기다리면 저절로 켜지고, 한가해지면 풀립니다. 사이트 설정 \"스로틀링\"의 traffic.*", busy));
    }
}
