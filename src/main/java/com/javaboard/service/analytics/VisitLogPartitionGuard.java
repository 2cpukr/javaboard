package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.partition.MonthlyPartitions;
import com.javaboard.service.partition.PartitionDropGuard;
import com.javaboard.service.partition.PartitionedTable;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

/** Keeps a month of {@code visit_logs} until its last day is as old as the rows are kept ({@link DailyVisitors}). */
@Component
public class VisitLogPartitionGuard implements PartitionDropGuard {

    static final String TABLE = "visit_logs";
    public static final String REFUSED = "보관 기간(" + DailyVisitors.LOG_RETENTION_DAYS + "일)이 지나지 않아 지울 수 없습니다.";

    private final StorageTimeZone storageTimeZone;

    public VisitLogPartitionGuard(StorageTimeZone storageTimeZone) {
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public Optional<String> refusal(PartitionedTable table, String partition) {
        if (!TABLE.equals(table.name())) {
            return Optional.empty();
        }
        var oldestKept = LocalDate.now(storageTimeZone.zone()).minusDays(DailyVisitors.LOG_RETENTION_DAYS);
        return MonthlyPartitions.month(table, partition).filter(month -> !month.atEndOfMonth().isBefore(oldestKept))
                .map(month -> REFUSED);
    }
}
