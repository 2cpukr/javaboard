package com.javaboard.service.point;

import com.javaboard.service.partition.PartitionedTable;
import com.javaboard.service.partition.RetainedLogs;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.javaboard.service.partition.PartitionedTables.quote;

/**
 * Keeps the point history ({@code point_histories}) for {@value #KEY} months (사용자 결정 2026-12-20): before the 15th's
 * cleanup drops a past month, the points still left in that month's entries go ({@link PointLedger#retire}, one
 * transaction per member), so members' balances fall by them and {@link PointHistoryPartitionGuard} lets the month go.
 * A validity ({@code point.expire_days}) shorter than the period makes them go earlier, as before.
 */
@Component
public class PointRetention implements RetainedLogs {

    public static final String KEY = "log.point_retention_months";
    static final String TABLE = "point_histories";

    private final JdbcTemplate jdbc;
    private final PointLedger ledger;
    private final TransactionTemplate transactions;

    public PointRetention(JdbcTemplate jdbc, PointLedger ledger, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.ledger = ledger;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of(TABLE), 24, 1,
                "포인트 내역을 보관할 개월 수 (1~120). 지울 달에 아직 남은 포인트는 그때 사라지고 회원 포인트가 그만큼 줄어듦"));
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
    }
}
