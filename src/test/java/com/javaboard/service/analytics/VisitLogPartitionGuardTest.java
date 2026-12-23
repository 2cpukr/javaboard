package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.partition.MonthlyPartitions;
import com.javaboard.service.partition.PartitionedTable;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

/** The visits of the last 31 days stay whoever asks; months wholly before them, and other tables, are not held. */
class VisitLogPartitionGuardTest {

    private final StorageTimeZone zone = new StorageTimeZone("Asia/Seoul");
    private final VisitLogPartitionGuard guard = new VisitLogPartitionGuard(zone);

    @Test
    void aMonthStaysUntilItsLastDayIsOlderThanTheVisitsKept() {
        var visits = new PartitionedTable("visit_logs", "visit_date", false);
        var month = YearMonth.now(zone.zone());
        assertThat(guard.refusal(visits, MonthlyPartitions.partition(visits, month.minusMonths(1))))
                .contains(VisitLogPartitionGuard.REFUSED);
        assertThat(guard.refusal(visits, MonthlyPartitions.partition(visits, month.minusMonths(3)))).isEmpty();
        var searches = new PartitionedTable("search_logs", "created_at", false);
        assertThat(guard.refusal(searches, MonthlyPartitions.partition(searches, month.minusMonths(1)))).isEmpty();
    }
}
