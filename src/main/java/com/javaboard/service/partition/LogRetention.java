package com.javaboard.service.partition;

import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.PeriodText;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.partition.RetainedLogs.Period;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.ErrorPlace;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.settings.StoredSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * How long the logs (audit logs, searches, downloads) are kept, in months, set by the administrator, and the monthly job that removes the older ones:
 * on the 15th (storage time zone; checked every day, so a missed 15th is caught up the next day) the month partitions (V26) of each log table whose whole month is older than its
 * period are dropped at once (DETACH, then DROP), never deleted row by row, so the tables are not left to be vacuumed.
 * Databases without partitions (H2, MariaDB) keep every row. A {@link PartitionDropGuard} refusal keeps a month.
 */
@Component
public class LogRetention implements SiteSettingDefinitions {

    /** Administrator changes ({@code admin_audit_logs}). */
    public static final String ADMIN_KEY = "log.admin_retention_months";
    /** Sign-ins and refused requests ({@code security_audit_logs}). */
    public static final String ACCESS_KEY = "log.access_retention_months";
    /** Members' own account changes and posts ({@code member_audit_logs}, {@code board_audit_logs}). */
    public static final String AUDIT_KEY = "log.audit_retention_months";
    /** Board searches ({@code search_logs}); the daily keyword counts have their own period ({@code SearchStatsRetention}). */
    public static final String SEARCH_KEY = "log.search_retention_months";
    /** Attachment downloads ({@code attachment_downloads}). */
    public static final String DOWNLOAD_KEY = "log.download_retention_months";
    /**
     * The default and the least months of administrators' actions: they hold who was given or lost administrator rights,
     * which Korean law (개인정보의 안전성 확보조치 기준 제5조 제3항) asks to be kept for three years.
     */
    static final int ADMIN_MONTHS = 36;
    static final int MAX_MONTHS = 120;
    /** The day of the month the logs are cleaned up. */
    static final int DUE_DAY = 15;
    static final String JOB_KEY = "LogRetention.removeExpired";
    static final String JOB_LABEL = "보관 기간 지난 로그 파티션 지우기";

    private static final Logger log = LoggerFactory.getLogger(LogRetention.class);

    /** The core's kept logs; other modules add theirs with a {@link RetainedLogs} bean. */
    static final List<Period> PERIODS = List.of(
            new Period(ADMIN_KEY, List.of("admin_audit_logs"), ADMIN_MONTHS, ADMIN_MONTHS,
                    "관리자 접속·작업 기록(관리자 감사 로그)을 보관할 기간 (3년~10년, 권한을 주고 바꾸고 뺀 기록은 3년 이상 보관해야 함)"),
            new Period(ACCESS_KEY, List.of("security_audit_logs"), RetainedLogs.DEFAULT_MONTHS, RetainedLogs.EVIDENCE_MONTHS,
                    "접속 로그(로그인 성공·실패, 거부된 요청; 보안 로그)를 보관할 기간 (1년~10년)"),
            new Period(AUDIT_KEY, List.of("member_audit_logs", "board_audit_logs"), RetainedLogs.DEFAULT_MONTHS, RetainedLogs.EVIDENCE_MONTHS,
                    "감사 로그(회원 본인 작업, 글·댓글)를 보관할 기간 (1년~10년)"),
            new Period(SEARCH_KEY, List.of("search_logs"), RetainedLogs.DEFAULT_MONTHS, RetainedLogs.LEAST_MONTHS,
                    "게시판 검색 기록을 보관할 기간 (3개월~10년, 날짜별 검색어 집계는 따로 설정)"),
            new Period(DOWNLOAD_KEY, List.of("attachment_downloads"), RetainedLogs.DEFAULT_MONTHS, RetainedLogs.EVIDENCE_MONTHS,
                    "첨부 파일 다운로드 기록을 보관할 기간 (1년~10년)"));

    private final PartitionedTables tables;
    private final MonthlyPartitions monthly;
    private final List<PartitionDropGuard> guards;
    private final StoredSettings settings;
    private final NewTransaction transaction;
    private final StorageTimeZone storageTimeZone;
    private final AdminAlerts alerts;
    private final List<RetainedLogs> others;

    public LogRetention(PartitionedTables tables, MonthlyPartitions monthly, List<PartitionDropGuard> guards,
                        StoredSettings settings, NewTransaction transaction,
                        StorageTimeZone storageTimeZone, AdminAlerts alerts,
                        List<RetainedLogs> others) {
        this.tables = tables;
        this.monthly = monthly;
        this.guards = guards;
        this.settings = settings;
        this.transaction = transaction;
        this.storageTimeZone = storageTimeZone;
        this.alerts = alerts;
        this.others = others;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.KEEPING;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return periods().stream().map(period -> setting(period).months(
                period.description() + ". 매월 15일에 기간이 지난 달을 통째로 지움",
                "보관 기간은 " + PeriodText.months(period.minMonths(), MAX_MONTHS) + " 사이의 정수로 입력하세요.")).toList();
    }

    private static NumberSetting setting(Period period) {
        return new NumberSetting(period.key(), period.defaultMonths(), period.minMonths(), MAX_MONTHS);
    }

    /** Every kept log: the core's and those of {@link RetainedLogs} beans. */
    List<Period> periods() {
        var all = new ArrayList<>(PERIODS);
        others.forEach(module -> all.addAll(module.retainedLogs()));
        return all;
    }

    /** The months kept for a setting ({@link #ADMIN_KEY} and so on). */
    public int months(String key) {
        var period = periods().stream().filter(candidate -> candidate.key().equals(key)).findFirst().orElseThrow();
        return settings.number(setting(period));
    }

    /** The first day whose records are kept for a setting: the day after the last month that {@link #removeExpired()} drops. */
    public LocalDate oldestKept(String key, LocalDate today) {
        return dueMonth(today).minusMonths(months(key)).atDay(1);
    }

    /** The months the table's rows are kept; empty for a table without a period here. */
    OptionalInt monthsOf(PartitionedTable table) {
        return periods().stream().filter(period -> period.tables().contains(table.name()))
                .mapToInt(period -> months(period.key())).findFirst();
    }

    /**
     * Drops the expired month partitions of every kept log; returns the partitions dropped. Runs every day and at
     * startup, but a month only becomes due on its {@value #DUE_DAY}th ({@link #dueMonth}), so the 15th's run does the
     * work and the other days find nothing; when the 15th's run did not happen (server down, failure), the next run
     * catches up the same month, says so in the log, and never moves the work to the next month.
     */
    @JobLabel(JOB_LABEL)
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "${javaboard.log.retention-cron:0 30 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public List<String> removeExpired() {
        return removeExpired(LocalDate.now(storageTimeZone.zone()));
    }

    List<String> removeExpired(LocalDate today) {
        var byName = new HashMap<String, PartitionedTable>();
        tables.byMonth().forEach(table -> byName.put(table.name(), table));
        var current = dueMonth(today);
        var dropped = new ArrayList<String>();
        for (var period : periods()) {
            var months = months(period.key());
            for (var name : period.tables()) {
                var table = byName.get(name);
                if (table != null) {
                    dropped.addAll(drop(table, current, months));
                }
            }
        }
        if (!dropped.isEmpty() && today.getDayOfMonth() != DUE_DAY) {
            log.warn("Log retention did not run on {}-{}; caught up on {}: {}", current, DUE_DAY, today, dropped);
            alerts.raise(AdminAlerts.JOB_MISSED, JOB_KEY, "예약 작업 안 돎: " + JOB_LABEL, current + "-" + DUE_DAY + " 로그 정리가 돌지 않아 " + today
                    + "에 지웠습니다: " + String.join(", ", dropped));
        }
        return dropped;
    }

    /** The month whose {@value #DUE_DAY}th has come: this month from the 15th, the month before until then. */
    static YearMonth dueMonth(LocalDate today) {
        var month = YearMonth.from(today);
        return today.getDayOfMonth() >= DUE_DAY ? month : month.minusMonths(1);
    }

    private List<String> drop(PartitionedTable table, YearMonth current, int months) {
        var dropped = new ArrayList<String>();
        for (var partition : tables.partitions(table)) {
            var month = MonthlyPartitions.month(table, partition.name());
            if (month.isEmpty() || !expired(month.get(), current, months)) {
                continue;
            }
            try {
                others.forEach(module -> module.beforeDrop(table, partition.name()));
                if (refused(table, partition.name())) {
                    continue;
                }
                transaction.run(() -> monthly.drop(table, month.get()));
                dropped.add(partition.name());
                log.info("Log partition {} dropped: kept {} months (about {} rows, {} bytes)", partition.name(),
                        months, Math.max(partition.rowEstimate(), 0), partition.bytes());
            } catch (RuntimeException e) {
                if (!tables.exists(partition.name())) {
                    // Another server (same job, same time) dropped it first: nothing failed.
                    log.info("Log partition {} already dropped by another server", partition.name());
                    continue;
                }
                log.error("Log partition {} not dropped", partition.name(), e);
                alerts.raise(AdminAlerts.JOB_FAILED, JOB_KEY, AdminAlerts.JOB_FAILED_TITLE + JOB_LABEL, partition.name() + " 파티션을 지우지 못했습니다: " + ErrorPlace.of(e));
            }
        }
        return dropped;
    }

    /**
     * Whether every row of {@code month} is older than {@code months} months counted from the due month: on 2026-12-15 with 12 months, 2025-11 and
     * before go and 2025-12 stays, so at least the whole period is always kept.
     */
    static boolean expired(YearMonth month, YearMonth current, int months) {
        return month.isBefore(current.minusMonths(months));
    }

    private boolean refused(PartitionedTable table, String partition) {
        var refusal = guards.stream().map(guard -> guard.refusal(table, partition)).flatMap(Optional::stream).findFirst();
        refusal.ifPresent(reason -> log.info("Log partition {} kept: {}", partition, reason));
        return refusal.isPresent();
    }
}
