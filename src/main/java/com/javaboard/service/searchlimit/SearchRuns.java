package com.javaboard.service.searchlimit;

import com.javaboard.exception.SearchBusyException;
import com.javaboard.service.common.SharedReads;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.traffic.BusyTimes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.QueryTimeoutException;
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
 * connection, and is then refused ({@link SearchBusyException}), as is one the database stopped for taking too long. The
 * same search asked by several people at once runs once for all of them.
 * <p>
 * While the site is busy ({@link BusyTimes}) fewer run, and a member's search goes before those of visitors and robots,
 * who are also refused sooner ({@link #VISITOR_BUSY_WAIT}): there may be many of them, and each waiting one holds a
 * thread of the server. Call it outside a transaction, or the waiting search holds a connection after all.
 */
@Component
public class SearchRuns implements SiteSettingDefinitions {

    public static final String KEY = "search.concurrent_limit";
    /** How long a request waits for another's answer to the same search. */
    private static final Duration SAME_SEARCH_WAIT = Duration.ofSeconds(10);
    private static final Duration VISITOR_BUSY_WAIT = Duration.ofSeconds(1);
    private static final NumberSetting SETTING = new NumberSetting(KEY, 5, 0, 100);

    private final CachedSetting<Integer> limit;
    private final BusyTimes times;
    private final Duration turnWait;
    private final SharedReads<Object> same = new SharedReads<>(SAME_SEARCH_WAIT);
    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition ended = lock.newCondition();
    private int running;
    private int membersWaiting;

    public SearchRuns(SettingCache settings, BusyTimes times, @Value("${javaboard.search.turn-wait:3s}") Duration turnWait) {
        this.times = times;
        this.turnWait = turnWait;
        this.limit = settings.number(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SERVER;
    }

    /** Not one of the database's limits: as open to other administrators as before it came to this group. */
    @Override
    public boolean superAdminOnly(String key) {
        return false;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
                "게시판 검색과 사이트 검색을 동시에 몇 개까지 돌릴지 (넘으면 3초까지 차례를 기다리고, 그래도 안 되면 잠시 뒤 다시 검색하라고 안내, "
                        + "0이면 제한 없음, 0~100)",
                "동시 검색 수는 0~100 사이의 정수로 입력하세요."));
    }

    /**
     * What {@code kept} has of this search, or {@code search}'s answer, run in turn.
     *
     * @param member whether a signed-in member searches
     * @throws SearchBusyException no turn came in time, or the search took too long
     */
    public <T> T run(Object key, boolean member, Supplier<Optional<T>> kept, Supplier<T> search) {
        return same.get(key, kept, () -> inTurn(member, search));
    }

    private <T> T inTurn(boolean member, Supplier<T> search) {
        takeTurn(member);
        try {
            return search.get();
        } catch (QueryTimeoutException stopped) {
            throw SearchBusyException.tooLong();
        } finally {
            lock.lock();
            try {
                running--;
                ended.signalAll();
            } finally {
                lock.unlock();
            }
        }
    }

    private void takeTurn(boolean member) {
        // Read before the lock: it may come from the database.
        int most = times.searches(limit.get());
        long left = (!member && times.busy() && VISITOR_BUSY_WAIT.compareTo(turnWait) < 0 ? VISITOR_BUSY_WAIT : turnWait).toNanos();
        lock.lock();
        try {
            if (member) {
                membersWaiting++;
            }
            while (most > 0 && running >= most || !member && membersWaiting > 0 && times.busy()) {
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
            if (member) {
                membersWaiting--;
            }
            lock.unlock();
        }
    }
}
