package com.javaboard.service.point;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.point.PointReason;
import com.javaboard.repository.point.PointOnceRepository;
import com.javaboard.service.partition.MonthlyPartitions;
import com.javaboard.service.partition.PartitionedTable;
import com.javaboard.service.partition.RetainedLogs;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.javaboard.service.partition.PartitionedTables.quote;

/**
 * Keeps the point history ({@code point_histories}) for {@value #KEY} months (사용자 결정 2026-12-20): before the 15th's
 * cleanup drops a past month, the points still left in that month's entries go ({@link PointLedger#retire}, one
 * transaction per member), so members' balances fall by them and {@link PointHistoryPartitionGuard} lets the month go.
 * A validity ({@code point.expire_days}) shorter than the period makes them go earlier, as before. With the month go
 * the {@code point_once} rows that tell on which days members signed in or voted ({@link PointReason#daily}); those of
 * posts and comments stay, or reading an old post would be charged again.
 */
@Component
public class PointRetention implements RetainedLogs {

    public static final String KEY = "log.point_retention_months";
    static final String TABLE = "point_histories";

    private final JdbcTemplate jdbc;
    private final PointLedger ledger;
    private final TransactionTemplate transactions;
    private final PointOnceRepository onces;
    private final StorageTimeZone storageTimeZone;

    public PointRetention(JdbcTemplate jdbc, PointLedger ledger, TransactionTemplate transactions,
                          PointOnceRepository onces, StorageTimeZone storageTimeZone) {
        this.jdbc = jdbc;
        this.ledger = ledger;
        this.transactions = transactions;
        this.onces = onces;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of(TABLE), DEFAULT_MONTHS, EVIDENCE_MONTHS,
                "포인트 내역을 보관할 개월 수 (12~120). 지울 달에 아직 남은 포인트는 그때 사라지고 회원 포인트가 그만큼 줄어듦"));
    }

    @Override
    public void beforeDrop(PartitionedTable table, String partition) {
        if (!TABLE.equals(table.name())) {
            return;
        }
        Map<Long, List<Long>> byMember = new LinkedHashMap<>();
        jdbc.query("SELECT id, user_id FROM " + quote(partition) + " WHERE remaining_points > 0 AND expired = false",
                row -> {
                    byMember.computeIfAbsent(row.getLong("user_id"), id -> new ArrayList<>()).add(row.getLong("id"));
                });
        byMember.forEach((userId, ids) -> transactions.executeWithoutResult(status -> ledger.retire(userId, ids)));
        MonthlyPartitions.month(table, partition).ifPresent(this::forgetDays);
    }

    /** Deletes the once-only rows of days up to the end of {@code month}. */
    void forgetDays(YearMonth month) {
        var end = month.plusMonths(1).atDay(1).atStartOfDay(storageTimeZone.zone()).toInstant();
        var reasons = Stream.of(PointReason.values()).filter(PointReason::daily).map(PointReason::name).toList();
        transactions.executeWithoutResult(status -> onces.deleteOf(reasons, end));
    }
}
