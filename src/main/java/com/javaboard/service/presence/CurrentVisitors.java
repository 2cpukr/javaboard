package com.javaboard.service.presence;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.visitor.VisitorIdentity;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The current visitors count ("현재 접속자"): people who requested a site page or used the member app within the last
 * {@value #WINDOW_KEY} minutes (set by administrators). A member counts once however many browsers they use, a guest
 * once per IP address and browser; robots are not counted. Visitors are kept in the {@link PresenceStore} as hashed
 * keys. To spare the store, a visitor is written again only after a third of the window (at most a minute), and the
 * count is read again only every {@code javaboard.presence.count-cache}.
 */
@Service
public class CurrentVisitors implements SiteSettingDefinitions {

    public static final String WINDOW_KEY = "presence.window_minutes";
    static final int DEFAULT_WINDOW = 5;
    static final int MIN_WINDOW = 1;
    static final int MAX_WINDOW = 60;
    private static final Duration MAX_WRITE_INTERVAL = Duration.ofMinutes(1);
    /** Beyond this many visitors in the window, new ones are written on every request instead of remembered. */
    private static final int MAX_REMEMBERED = 100_000;
    private static final Logger log = LoggerFactory.getLogger(CurrentVisitors.class);

    private final PresenceStore store;
    private final CachedSetting<Integer> window;
    private final Duration countCache;
    /** When each visitor was last written by this server, so most page requests write nothing. */
    private final Map<String, Instant> written = new ConcurrentHashMap<>();
    private volatile Count count = new Count(Instant.EPOCH, 0, 0);

    private record Count(Instant readAt, long value, long members) {
    }

    public CurrentVisitors(PresenceStore store, SettingCache settings,
                           @Value("${javaboard.presence.count-cache:5s}") Duration countCache) {
        this.store = store;
        this.countCache = countCache;
        this.window = settings.of(WINDOW_KEY, value -> Optional.of(
                SiteSettingDefinition.clampedNumber(value, MIN_WINDOW, MAX_WINDOW, DEFAULT_WINDOW)), DEFAULT_WINDOW);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(WINDOW_KEY, DEFAULT_WINDOW, MIN_WINDOW, MAX_WINDOW,
                "현재 접속자로 셀 시간(분): 마지막으로 페이지를 연 뒤 이 시간 안이면 접속 중 (" + MIN_WINDOW + "~" + MAX_WINDOW + ")",
                "현재 접속자 기준 시간은 " + MIN_WINDOW + "~" + MAX_WINDOW + " 사이의 분(정수)이어야 합니다."));
    }

    /** The counting window now in force. */
    public Duration window() {
        return Duration.ofMinutes(window.get());
    }

    /**
     * Counts the visitor of this site page request and returns the number of current visitors (at least 1 when this
     * visitor counts). A store that cannot be reached never breaks the page: the visit is then not counted.
     */
    public long visit(HttpServletRequest request, Authentication authentication) {
        return record(request, authentication) ? Math.max(current(), 1) : current();
    }

    /** Counts the visitor of this request without reading the count; whether they count (robots do not). */
    public boolean record(HttpServletRequest request, Authentication authentication) {
        var visitor = VisitorIdentity.of(request, authentication);
        if (visitor.isEmpty()) {
            return false;
        }
        var key = visitor.get().key();
        // A member's key is marked so the members can be counted apart (the hash itself is lowercase hexadecimal).
        record(visitor.get().member() ? PresenceStore.MEMBER_PREFIX + key.substring(1) : key, Instant.now());
        return true;
    }

    private void record(String key, Instant now) {
        var last = written.get(key);
        if (last != null && last.plus(writeInterval()).isAfter(now)) {
            return;
        }
        try {
            store.touch(key, now);
            if (last != null || written.size() < MAX_REMEMBERED) {
                written.put(key, now);
            }
        } catch (RuntimeException e) {
            log.warn("Could not record a current visitor: {}", e.toString());
        }
    }

    private Duration writeInterval() {
        var third = window().dividedBy(3);
        return third.compareTo(MAX_WRITE_INTERVAL) < 0 ? third : MAX_WRITE_INTERVAL;
    }

    /** The number of current visitors, read from the store at most every {@code count-cache}. */
    public long current() {
        return read().value();
    }

    /** The members among the current visitors (read with them, in the same query). */
    public long currentMembers() {
        return read().members();
    }

    private Count read() {
        var now = Instant.now();
        var cached = count;
        if (cached.readAt().plus(countCache).isAfter(now)) {
            return cached;
        }
        try {
            var read = store.countWithMembersSince(now.minus(window()));
            var value = new Count(now, read.all(), read.members());
            count = value;
            return value;
        } catch (RuntimeException e) {
            log.warn("Could not count current visitors: {}", e.toString());
            return cached;
        }
    }

    /** Forgets visitors outside the window, in the store and in this server's memory. */
    @JobLabel("지난 현재 접속자 지우기")
    @Scheduled(fixedDelayString = "${javaboard.presence.cleanup-interval:60s}")
    public void removeExpired() {
        var before = Instant.now().minus(window());
        written.values().removeIf(at -> at.isBefore(before));
        store.removeBefore(before);
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (WINDOW_KEY.equals(event.key())) {
            window.evict();
            count = new Count(Instant.EPOCH, 0, 0);
        }
    }
}
