package com.javaboard.service.partition;

import com.javaboard.service.system.JobLabel;
import com.javaboard.config.StorageTimeZone;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

import static com.javaboard.service.partition.PartitionedTables.quote;

/**
 * Keeps the partitions of the tables partitioned by month (V26: audit logs, visits, searches, downloads) made from
 * the current month to {@link #MONTHS_AHEAD} months ahead, at startup and every night, so writing a log never meets
 * a missing month. Months are those of the storage time zone, the zone stored times are written in.
 */
@Component
public class MonthlyPartitions {

    public static final int MONTHS_AHEAD = 12;
    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");

    private final PartitionedTables tables;
    private final StorageTimeZone storageTimeZone;

    public MonthlyPartitions(PartitionedTables tables, StorageTimeZone storageTimeZone) {
        this.tables = tables;
        this.storageTimeZone = storageTimeZone;
    }

    @EventListener(ApplicationReadyEvent.class)
    @JobLabel("다음 달 파티션 미리 만들기")
    @Scheduled(cron = "0 0 3 * * *", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void ensure() {
        var first = currentMonth();
        for (var table : tables.byMonth()) {
            for (int ahead = 0; ahead <= MONTHS_AHEAD; ahead++) {
                create(table, first.plusMonths(ahead));
            }
        }
    }

    /** The partition name of a month: {@code security_audit_logs_p202612}. */
    public static String partition(PartitionedTable table, YearMonth month) {
        return table.name() + "_p" + month.format(SUFFIX);
    }

    /** The month of a partition named by {@link #partition}; empty for any other name. */
    public static Optional<YearMonth> month(PartitionedTable table, String partition) {
        var prefix = table.name() + "_p";
        if (!partition.startsWith(prefix) || partition.length() != prefix.length() + 6) {
            return Optional.empty();
        }
        try {
            return Optional.of(YearMonth.parse(partition.substring(prefix.length()), SUFFIX));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /** The month now in the storage time zone; its partition and later ones are being written or will be. */
    public YearMonth currentMonth() {
        return YearMonth.now(storageTimeZone.zone());
    }

    /**
     * Removes a month's partition and its rows for good: detached first, then dropped, in the caller's transaction.
     * Callers decide whether the month may go ({@code PartitionAdminService}).
     */
    public void drop(PartitionedTable table, YearMonth month) {
        var partition = quote(partition(table, month));
        tables.execute("ALTER TABLE " + quote(table.name()) + " DETACH PARTITION " + partition);
        tables.execute("DROP TABLE " + partition);
    }

    private void create(PartitionedTable table, YearMonth month) {
        tables.execute("CREATE TABLE IF NOT EXISTS " + quote(partition(table, month)) + " PARTITION OF "
                + quote(table.name()) + " FOR VALUES FROM ('" + month.atDay(1) + "') TO ('"
                + month.plusMonths(1).atDay(1) + "')");
    }
}
