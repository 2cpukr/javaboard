package com.javaboard.service.partition;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.partition.PartitionTableView;
import com.javaboard.dto.partition.PartitionView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.ByteSizes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The DB partition screen (menu {@value #MENU}, super administrators only): every partitioned table of the schema
 * (PostgreSQL; none on other databases) with its partitions' row estimates and sizes. A month before the current one
 * (storage time zone) of a table partitioned by month may be dropped with all its rows once the table's period
 * ({@link LogRetention}) is over, so nobody can remove what an account did last month, unless a
 * {@link PartitionDropGuard} keeps it; the drop is audited as {@code PARTITION_DROP} in the same transaction.
 * Partitions by board come and go with their boards and are only shown.
 */
@Service
public class PartitionAdminService {

    public static final String MENU = "partitions";
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");
    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("yyyy-MM");

    private final PartitionedTables tables;
    private final MonthlyPartitions monthly;
    private final LogRetention retention;
    private final List<PartitionDropGuard> guards;
    private final AuditRecorder auditRecorder;

    public PartitionAdminService(PartitionedTables tables, MonthlyPartitions monthly, LogRetention retention,
                                 List<PartitionDropGuard> guards, AuditRecorder auditRecorder) {
        this.tables = tables;
        this.monthly = monthly;
        this.retention = retention;
        this.guards = guards;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public List<PartitionTableView> tables() {
        var current = monthly.currentMonth();
        return tables.all().stream().map(table -> {
            var found = tables.partitions(table);
            var kept = retention.monthsOf(table);
            var rows = found.stream().mapToLong(partition -> Math.max(partition.rowEstimate(), 0)).sum();
            var bytes = found.stream().mapToLong(PartitionedTables.Partition::bytes).sum();
            return new PartitionTableView(table.name(), !table.byList(), rows, ByteSizes.format(bytes),
                    found.stream().map(partition -> view(table, partition, current, kept)).toList());
        }).toList();
    }

    /** Drops the partition of {@code month} ({@code yyyyMM}) of a table partitioned by month; 404/409 as it may not. */
    @Transactional
    public void drop(String tableName, String month) {
        var table = tables.byMonth().stream().filter(candidate -> candidate.name().equals(tableName)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "월별 파티션 테이블이 아닙니다."));
        var yearMonth = parse(month);
        var name = MonthlyPartitions.partition(table, yearMonth);
        var partition = tables.partitions(table).stream().filter(candidate -> candidate.name().equals(name)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "파티션을 찾을 수 없습니다: " + name));
        if (!yearMonth.isBefore(monthly.currentMonth())) {
            throw new BusinessException(HttpStatus.CONFLICT, "이번 달과 앞으로의 달 파티션은 지울 수 없습니다.");
        }
        var kept = retention.monthsOf(table);
        if (within(yearMonth, monthly.currentMonth(), kept)) {
            throw new BusinessException(HttpStatus.CONFLICT, "보관 기간(" + kept.getAsInt() + "개월)이 지나지 않아 지울 수 없습니다.");
        }
        var refusal = refusal(table, name);
        if (refusal.isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, refusal.get());
        }
        monthly.drop(table, yearMonth);
        auditRecorder.recordAdminAction(AuditAction.PARTITION_DROP, name,
                "rows=" + Math.max(partition.rowEstimate(), 0) + ", bytes=" + partition.bytes());
    }

    private static YearMonth parse(String month) {
        try {
            return YearMonth.parse(month == null ? "" : month, MONTH);
        } catch (DateTimeParseException e) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "파티션을 찾을 수 없습니다.");
        }
    }

    /** Whether the month is still in the table's period; never for a table without one, which has only its guards. */
    private static boolean within(YearMonth month, YearMonth current, OptionalInt kept) {
        return kept.isPresent() && !LogRetention.expired(month, current, kept.getAsInt());
    }

    private Optional<String> refusal(PartitionedTable table, String partition) {
        return guards.stream().map(guard -> guard.refusal(table, partition)).flatMap(Optional::stream).findFirst();
    }

    private PartitionView view(PartitionedTable table, PartitionedTables.Partition partition, YearMonth current,
                               OptionalInt kept) {
        var size = ByteSizes.format(partition.bytes());
        if (table.byList()) {
            var boardPrefix = table.name() + "_b";
            var label = partition.name().startsWith(boardPrefix)
                    ? "게시판 " + partition.name().substring(boardPrefix.length()) : "기본";
            return new PartitionView(partition.name(), label, partition.rowEstimate(), size, "게시판", null, null);
        }
        var month = MonthlyPartitions.month(table, partition.name());
        if (month.isEmpty()) {
            return new PartitionView(partition.name(), partition.name(), partition.rowEstimate(), size, "-", null, null);
        }
        var label = month.get().format(LABEL);
        if (!month.get().isBefore(current)) {
            return new PartitionView(partition.name(), label, partition.rowEstimate(), size,
                    month.get().equals(current) ? "이번 달" : "예정", null, null);
        }
        if (within(month.get(), current, kept)) {
            return new PartitionView(partition.name(), label, partition.rowEstimate(), size, "보관 중", null, null);
        }
        return new PartitionView(partition.name(), label, partition.rowEstimate(), size, "지난 달",
                month.get().format(MONTH), refusal(table, partition.name()).orElse(null));
    }
}
