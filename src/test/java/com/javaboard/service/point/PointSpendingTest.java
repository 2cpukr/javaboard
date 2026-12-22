package com.javaboard.service.point;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.domain.point.PointReason;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.support.SqlLog;
import com.javaboard.support.WebIntegrationTest;
import com.javaboard.support.WithSqlCounts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spending from many small entries, read a part at a time and updated together, leaves the balance and what is left of
 * every entry exactly as taking them one by one, oldest-expiring first, does (the plain rule, written out here).
 * Usernames start with "psp-".
 */
@WithSqlCounts
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PointSpendingTest extends WebIntegrationTest {

    /** What the plain rule leaves of one entry. */
    private static final class Entry {
        private final long id;
        private final Instant expiresAt;
        private long left;

        private Entry(long id, Instant expiresAt, long left) {
            this.id = id;
            this.expiresAt = expiresAt;
            this.left = left;
        }
    }

    @Autowired
    private PointLedger ledger;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private PointHistoryRepository histories;

    @Autowired
    private UserRepository users;

    private int next;

    @BeforeAll
    void seed() {
        members().members("Spend!pass123", Map.of("psp-random", "쓰기무작위", "psp-other", "쓰기다른이", "psp-all", "쓰기모두",
                "psp-same", "쓰기한번에"));
    }

    private PointChange change(String username, long points) {
        return new PointChange(members().id(username), PointEntryType.ADJUST, points, PointReason.ADMIN_GRANT,
                "psp-" + next++, null, "테스트", false, false);
    }

    /** Entries of 1 to 9 points, some with nothing left, expiring in any order (several at one moment) or never. */
    private List<Entry> earn(String username, int count, Random random) {
        var day = Instant.now().truncatedTo(ChronoUnit.DAYS);
        return transactions.execute(status -> {
            var user = users.findByUsername(username).orElseThrow();
            var entries = new ArrayList<Entry>();
            for (int i = 0; i < count; i++) {
                long points = 1 + random.nextInt(9);
                long left = random.nextInt(10) == 0 ? 0 : 1 + random.nextInt((int) points);
                var expiresAt = random.nextInt(4) == 0 ? null : day.plus(1 + random.nextInt(60), ChronoUnit.DAYS);
                user.setPoints(user.getPoints() + left);
                var saved = histories.save(new PointHistory(user, PointEntryType.EARN, points, user.getPoints(), left, "적립",
                        PointReason.COMMENT_WRITE, "psp-" + next++, null, expiresAt));
                entries.add(new Entry(saved.getId(), expiresAt, left));
            }
            return entries;
        });
    }

    private static void spendOneByOne(List<Entry> entries, long points) {
        long wanted = points;
        for (var entry : entries.stream().sorted(Comparator.comparing((Entry entry) -> entry.expiresAt,
                Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(entry -> entry.id)).toList()) {
            long taken = Math.min(wanted, entry.left);
            entry.left -= taken;
            wanted -= taken;
        }
    }

    private void expectSame(String username, List<Entry> entries, long points) {
        var expected = new TreeMap<Long, Long>();
        entries.forEach(entry -> expected.put(entry.id, entry.left));
        var left = new TreeMap<Long, Long>();
        jdbcTemplate.query("SELECT id, remaining_points FROM point_histories WHERE user_id = ? AND delta_points > 0",
                row -> {
                    left.put(row.getLong(1), row.getLong(2));
                }, members().id(username));
        assertThat(left).as("what is left of every entry").isEqualTo(expected);
        assertThat(points(username)).as("the balance").isEqualTo(points);
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    @Test
    void whatIsLeftIsTheSameAsTakingTheEntriesOneByOne() {
        var random = new Random(23);
        var other = earn("psp-other", 40, random);
        long others = points("psp-other");
        var entries = earn("psp-random", 2_500, random);
        long points = points("psp-random");
        // Small charges, ones that end within an entry, and ones past the first entries read (100, 800, 6,400).
        for (long charge : new long[] {1, 7, 40, 333, 1, 1_900, 2_600, 5, 64}) {
            transactions.executeWithoutResult(status -> ledger.apply(change("psp-random", -charge)));
            spendOneByOne(entries, charge);
            points -= charge;
            expectSame("psp-random", entries, points);
        }
        expectSame("psp-other", other, others);
    }

    @Test
    void aChargeForMoreThanThereIsSpendsEverythingAndLeavesADebt() {
        var entries = earn("psp-all", 950, new Random(5));
        long points = points("psp-all");
        transactions.executeWithoutResult(status -> ledger.apply(change("psp-all", -(points + 30))));
        spendOneByOne(entries, points + 30);
        expectSame("psp-all", entries, -30);
        assertThat(entries).allMatch(entry -> entry.left == 0);
    }

    @Test
    void severalChargesInOneTransactionAndTogetherSpendEachPointOnce() {
        var entries = earn("psp-same", 600, new Random(11));
        long points = points("psp-same");
        transactions.executeWithoutResult(status -> {
            ledger.apply(change("psp-same", -150));
            ledger.apply(change("psp-same", -3));
            // What was spent above is gone from what is read later in the transaction.
            assertThat(histories.findSpendableOf(List.of(members().id("psp-same"))).stream()
                    .mapToLong(PointHistory::getRemainingPoints).sum()).isEqualTo(points - 153);
        });
        transactions.executeWithoutResult(status -> ledger.applyAll(List.of(change("psp-same", -2), change("psp-same", -211),
                change("psp-same", -90))));
        spendOneByOne(entries, 150 + 3 + 2 + 211 + 90);
        expectSame("psp-same", entries, points - 456);
    }

    @Test
    void entriesSpentUpAreUpdatedTogether() throws Exception {
        earn("psp-other", 400, new Random(3));
        var updates = SqlLog.during(() -> transactions.executeWithoutResult(status ->
                ledger.apply(change("psp-other", -700)))).stream().filter(sql -> sql.startsWith("update point_histories")).toList();
        assertThat(updates).as("one for the entries spent up, one for the entry spent in part").hasSizeLessThanOrEqualTo(2);
    }
}
