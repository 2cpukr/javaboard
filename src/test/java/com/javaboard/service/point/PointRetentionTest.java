package com.javaboard.service.point;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.point.PointReason;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * With a month of the point history go the once-only rows that tell on which days a member was here, and no others: an
 * old post read again is not charged again (design review PR 810, D10). {@code db/PostgresFeaturesTest} drops a real
 * partition. Usernames start with "prt-".
 */
class PointRetentionTest extends WebIntegrationTest {

    private static final YearMonth MONTH = YearMonth.of(2024, 6);

    @Autowired
    private PointRetention retention;

    @Autowired
    private PointLedger ledger;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private StorageTimeZone storageTimeZone;

    private long member;

    private void once(PointReason reason, String refId, Instant at) {
        transactions.executeWithoutResult(status -> ledger.apply(PointChange.once(member, 1, reason, refId, null)));
        jdbcTemplate.update("UPDATE point_once SET created_at = ? WHERE user_id = ? AND ref_id = ?", at.atZone(storageTimeZone.zone()).toLocalDateTime(), member, refId);
    }

    private Instant start(LocalDate day) {
        return day.atStartOfDay(storageTimeZone.zone()).toInstant();
    }

    @Test
    void onlyRowsForDaysOfTheMonthAndBeforeGo() {
        members().members("Retention!pass123", Map.of("prt-member", "보관회원"));
        member = members().id("prt-member");
        var firstOfNext = start(MONTH.plusMonths(1).atDay(1));
        once(PointReason.LOGIN, "2024-05-04", start(LocalDate.of(2024, 5, 4)));
        once(PointReason.LOGIN, "2024-06-30", firstOfNext.minusSeconds(1));
        once(PointReason.LOGIN, "2024-07-01", firstOfNext);
        once(PointReason.DAILY_VOTE, "2024-06-04:vote", start(LocalDate.of(2024, 6, 4)));
        once(PointReason.ARTICLE_READ, "990001", start(LocalDate.of(2024, 6, 5)));
        once(PointReason.RECOMMENDED, "990001:990002", start(LocalDate.of(2024, 6, 6)));

        retention.forgetDays(MONTH);
        assertThat(jdbcTemplate.queryForList("SELECT ref_id FROM point_once WHERE user_id = ?", String.class, member))
                .containsExactlyInAnyOrder("2024-07-01", "990001", "990001:990002");
        assertThat(transactions.<Boolean>execute(status -> ledger.apply(PointChange.once(member, -1, PointReason.ARTICLE_READ, "990001", null)).isEmpty()))
                .as("read before: not charged again").isTrue();
        assertThat(List.of(PointReason.values())).filteredOn(PointReason::daily).containsExactly(PointReason.LOGIN, PointReason.DAILY_VOTE);
    }
}
