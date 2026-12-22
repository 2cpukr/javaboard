package com.javaboard.service.searchlimit;

import com.javaboard.exception.SearchBusyException;
import com.javaboard.service.common.SharedReads;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Runs the board and site searches on the database. A search of a common word is the heaviest page, and every running
 * one holds a database connection the other pages need, so at most {@value #KEY} of them (a site setting, 0: no limit)
 * run at once on this server. The next waits its turn for {@code javaboard.search.turn-wait} (3 s), holding no
 * connection, and is then refused ({@link SearchBusyException}). The same search asked by several people at once runs
 * once for all of them. Call it outside a transaction, or the waiting search holds a connection after all.
 */
@Component
public class SearchRuns implements SiteSettingDefinitions {

    public static final String KEY = "search.concurrent_limit";
    static final int DEFAULT = 5;
    static final int MAX = 100;
    /** How long a request waits for another's answer to the same search. */
    private static final Duration SAME_SEARCH_WAIT = Duration.ofSeconds(10);

    private final CachedSetting<Integer> limit;
    private final Duration turnWait;
    private final SharedReads<Object> same = new SharedReads<>(SAME_SEARCH_WAIT);
    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition ended = lock.newCondition();
    private int running;

    public SearchRuns(SettingCache settings, @Value("${javaboard.search.turn-wait:3s}") Duration turnWait) {
        this.turnWait = turnWait;
        this.limit = settings.of(KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "게시판 검색과 사이트 검색을 동시에 몇 개까지 돌릴지 (넘으면 3초까지 차례를 기다리고, 그래도 안 되면 잠시 뒤 다시 검색하라고 안내, "
                        + "0이면 제한 없음, 0~100)",
                "동시 검색 수는 0~100 사이의 정수로 입력하세요."));
    }

    /**
     * What {@code kept} has of this search, or {@code search}'s answer, run in turn.
     *
     * @throws SearchBusyException no turn came in time
     */
    public <T> T run(Object key, Supplier<Optional<T>> kept, Supplier<T> search) {
        return same.get(key, kept, () -> inTurn(search));
    }

    private <T> T inTurn(Supplier<T> search) {
        takeTurn();
        try {
            return search.get();
        } finally {
            lock.lock();
            try {
                running--;
                ended.signal();
            } finally {
                lock.unlock();
            }
        }
    }

    private void takeTurn() {
        // Read before the lock: it may come from the database.
        int most = limit.get();
        long left = turnWait.toNanos();
        lock.lock();
        try {
            while (most > 0 && running >= most) {
                if (left <= 0) {
                    throw new SearchBusyException();
                }
                left = ended.awaitNanos(left);
            }
            running++;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SearchBusyException();
        } finally {
            lock.unlock();
        }
    }
}
