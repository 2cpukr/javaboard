package com.javaboard.service.partition;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.settings.StoredSettings;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.system.AdminAlerts;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogRetentionTest {

    @Test
    void aModuleSettlesAMonthBeforeItIsDroppedAndAFailureKeepsIt() {
        var logs = new PartitionedTable("test_logs", "created_at", false);
        var settled = new java.util.ArrayList<String>();
        RetainedLogs module = new RetainedLogs() {
            @Override
            public List<Period> retainedLogs() {
                return List.of(new Period("log.test_retention_months", List.of("test_logs"), 6, 1, "test"));
            }

            @Override
            public void beforeDrop(PartitionedTable table, String partition) {
                if (partition.endsWith("202604")) {
                    throw new IllegalStateException("busy");
                }
                settled.add(partition);
            }
        };
        var withModule = new LogRetention(tables, monthly, List.of(guard), settings, transaction,
                mock(StorageTimeZone.class), alerts, List.of(module));
        when(tables.byMonth()).thenReturn(List.of(logs));
        when(tables.partitions(logs)).thenReturn(partitions("test_logs", "202603", "202604", "202612"));

        assertThat(withModule.removeExpired(DUE)).containsExactly("test_logs_p202603");
        assertThat(settled).containsExactly("test_logs_p202603");
        verify(monthly, never()).drop(logs, YearMonth.of(2026, 4));
        verify(alerts).raise(eq(AdminAlerts.JOB_FAILED), any(), any(), contains("test_logs_p202604"));
    }

    @Test
    void aPartitionAnotherServerDroppedFirstIsNoFailure() {
        when(tables.byMonth()).thenReturn(List.of(SECURITY));
        when(tables.partitions(SECURITY)).thenReturn(partitions("security_audit_logs", "202410", "202411"));
        doAnswer(invocation -> {
            throw new IllegalStateException("not a partition");
        }).when(monthly).drop(SECURITY, YearMonth.of(2024, 10));
        when(tables.exists("security_audit_logs_p202410")).thenReturn(false);

        assertThat(retention.removeExpired(DUE)).containsExactly("security_audit_logs_p202411");
        verify(alerts, never()).raise(any(), any(), any(), any());
    }

    private static final YearMonth NOW = YearMonth.of(2026, 12);
    private static final LocalDate DUE = LocalDate.of(2026, 12, 15);
    private static final PartitionedTable ADMIN = new PartitionedTable("admin_audit_logs", "created_at", false);
    private static final PartitionedTable SECURITY = new PartitionedTable("security_audit_logs", "created_at", false);
    private static final PartitionedTable ERRORS = new PartitionedTable("error_logs", "created_at", false);

    private final PartitionedTables tables = mock(PartitionedTables.class);
    private final MonthlyPartitions monthly = mock(MonthlyPartitions.class);
    private final StoredSettings settings = mock(StoredSettings.class);
    private final NewTransaction transaction = mock(NewTransaction.class);
    private final PartitionDropGuard guard = mock(PartitionDropGuard.class);
    private final AdminAlerts alerts = mock(AdminAlerts.class);
    private final LogRetention retention = new LogRetention(tables, monthly, List.of(guard), settings, transaction,
            mock(StorageTimeZone.class), alerts, List.of(() -> List.of(new RetainedLogs.Period(
            "log.test_retention_months", List.of("test_logs"), 6, 1, "test"))));

    LogRetentionTest() {
        when(settings.value(anyString())).thenReturn(Optional.empty());
        when(settings.number(any())).thenCallRealMethod();
        when(guard.refusal(any(), anyString())).thenReturn(Optional.empty());
        when(tables.exists(anyString())).thenReturn(true);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return null;
        }).when(transaction).run(any());
    }

    @Test
    void keepsTheWholePeriodAndDropsOnlyOlderMonths() {
        assertThat(LogRetention.expired(YearMonth.of(2025, 11), NOW, 12)).isTrue();
        assertThat(LogRetention.expired(YearMonth.of(2025, 12), NOW, 12)).isFalse();
        assertThat(LogRetention.expired(YearMonth.of(2023, 11), NOW, 36)).isTrue();
        assertThat(LogRetention.expired(YearMonth.of(2023, 12), NOW, 36)).isFalse();
    }

    @Test
    void dropsExpiredMonthsOfTheLogTablesWithTheirDefaults() {
        when(tables.byMonth()).thenReturn(List.of(ADMIN, SECURITY, ERRORS));
        when(tables.partitions(ADMIN)).thenReturn(partitions("admin_audit_logs", "202311", "202312", "202512"));
        when(tables.partitions(SECURITY)).thenReturn(partitions("security_audit_logs", "202411", "202412", "202612"));

        assertThat(retention.removeExpired(DUE)).containsExactly("admin_audit_logs_p202311", "security_audit_logs_p202411");
        verify(alerts, never()).raise(any(), any(), any(), any());

        verify(monthly).drop(ADMIN, YearMonth.of(2023, 11));
        verify(monthly).drop(SECURITY, YearMonth.of(2024, 11));
        verify(tables, never()).partitions(ERRORS);
    }

    @Test
    void aMonthIsDueFromItsFifteenthAndAMissedRunIsCaughtUpTheNextDays() {
        assertThat(LogRetention.dueMonth(LocalDate.of(2026, 12, 14))).isEqualTo(YearMonth.of(2026, 11));
        assertThat(LogRetention.dueMonth(DUE)).isEqualTo(NOW);
        assertThat(LogRetention.dueMonth(LocalDate.of(2027, 1, 3))).isEqualTo(NOW);
        when(tables.byMonth()).thenReturn(List.of(SECURITY));
        when(tables.partitions(SECURITY)).thenReturn(partitions("security_audit_logs", "202410", "202411", "202412"));

        assertThat(retention.removeExpired(LocalDate.of(2026, 12, 14))).containsExactly("security_audit_logs_p202410");
        verify(alerts).raise(eq(AdminAlerts.JOB_MISSED), any(), any(), contains("2026-11-15"));
        assertThat(retention.removeExpired(LocalDate.of(2026, 12, 16)))
                .containsExactly("security_audit_logs_p202410", "security_audit_logs_p202411");
        assertThat(retention.removeExpired(LocalDate.of(2027, 1, 2)))
                .containsExactly("security_audit_logs_p202410", "security_audit_logs_p202411");
    }

    @Test
    void followsTheSettingAndItsLeastValue() {
        var access = "3";
        var admin = "1";
        when(settings.value(LogRetention.ACCESS_KEY)).thenReturn(Optional.of(access));
        when(settings.value(LogRetention.ADMIN_KEY)).thenReturn(Optional.of(admin));

        assertThat(retention.months(LogRetention.ACCESS_KEY)).as("what shows who did what stays a year").isEqualTo(12);
        assertThat(retention.months(LogRetention.ADMIN_KEY)).isEqualTo(36);
        assertThat(retention.months(LogRetention.AUDIT_KEY)).isEqualTo(24);
        assertThat(retention.months(LogRetention.SEARCH_KEY)).isEqualTo(24);
        assertThat(retention.months(LogRetention.DOWNLOAD_KEY)).isEqualTo(24);
        assertThat(retention.months("log.test_retention_months")).isEqualTo(6);
    }

    @Test
    void theOldestKeptDayIsTheFirstOfTheOldestMonthNotYetDropped() {
        assertThat(retention.oldestKept(LogRetention.ACCESS_KEY, LocalDate.of(2026, 12, 14))).isEqualTo("2024-11-01");
        assertThat(retention.oldestKept(LogRetention.ACCESS_KEY, DUE)).isEqualTo("2024-12-01");
    }

    @Test
    void aGuardKeepsAMonth() {
        when(tables.byMonth()).thenReturn(List.of(SECURITY));
        when(tables.partitions(SECURITY)).thenReturn(partitions("security_audit_logs", "202401"));
        when(guard.refusal(SECURITY, "security_audit_logs_p202401")).thenReturn(Optional.of("kept"));

        assertThat(retention.removeExpired(DUE)).isEmpty();
        verify(monthly, never()).drop(any(), any());
    }

    @Test
    void noPartitionsNoDrops() {
        when(tables.byMonth()).thenReturn(List.of());

        assertThat(retention.removeExpired(DUE)).isEmpty();
    }

    private static List<PartitionedTables.Partition> partitions(String table, String... months) {
        return java.util.Arrays.stream(months).map(month -> new PartitionedTables.Partition(table + "_p" + month, 10, 8192))
                .toList();
    }
}
