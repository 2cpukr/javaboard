package com.javaboard.service.report;

import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardReportRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.point.PointQueryService;
import com.javaboard.service.point.PointSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Whether a member may report now, by {@link ReportRules} (posts, comments and messages alike). A refused member is
 * told only that they cannot report now, never which rule or until when (user decision: the reporting page links the
 * report policy).
 */
@Component
public class ReportLimits {

    public static final String REFUSED = "지금은 신고할 수 없습니다. 신고 정책을 확인하세요.";

    private final ReportRules rules;
    private final BoardReportRepository reports;
    private final UserRepository users;
    private final PointSettings pointSettings;
    private final PointQueryService points;
    private final StorageTimeZone storageTimeZone;
    private final MemberWriteGate gate;

    public ReportLimits(ReportRules rules, BoardReportRepository reports, UserRepository users,
                        PointSettings pointSettings, PointQueryService points, StorageTimeZone storageTimeZone,
                        MemberWriteGate gate) {
        this.gate = gate;
        this.rules = rules;
        this.reports = reports;
        this.users = users;
        this.pointSettings = pointSettings;
        this.points = points;
        this.storageTimeZone = storageTimeZone;
    }

    /** Whether {@code memberId} may report something of {@code authorId} (null for a visitor's) now. */
    public boolean allows(Long memberId, Long authorId) {
        var now = Instant.now();
        if (rules.falseLimit() > 0
                && reports.countByReporterIdAndFalseAtGreaterThanEqual(memberId, daysBefore(now, rules.falseDays()))
                >= rules.falseLimit()) {
            return false;
        }
        if (rules.memberDays() > 0 && users.findCreatedAtById(memberId)
                .map(joined -> joined.isAfter(daysBefore(now, rules.memberDays()))).orElse(true)) {
            return false;
        }
        if (rules.minPoints() > 0 && pointSettings.enabled()
                && points.balance(memberId).orElse(0L) < rules.minPoints()) {
            return false;
        }
        if (rules.dailyLimit() > 0 && reports.countByReporterIdAndCreatedAtGreaterThanEqual(memberId, startOfToday())
                >= rules.dailyLimit()) {
            return false;
        }
        if (rules.sameMemberDays() > 0 && authorId != null && reports.existsByReporterIdAndTargetAuthorIdAndCreatedAtGreaterThanEqual(
                memberId, authorId, daysBefore(now, rules.sameMemberDays()))) {
            return false;
        }
        return rules.reportedDays() == 0 || !reports.reportedSince(memberId, daysBefore(now, rules.reportedDays()));
    }

    /**
     * 403 {@link #REFUSED} unless {@link #allows}; in the transaction that saves the report, with the member's
     * {@link MemberWriteGate} held, so reports sent at the same moment count one another.
     */
    public void require(Long memberId, Long authorId) {
        gate.hold(memberId);
        if (!allows(memberId, authorId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, REFUSED);
        }
    }

    private static Instant daysBefore(Instant now, int days) {
        return now.minus(Duration.ofDays(days));
    }

    private Instant startOfToday() {
        var zone = storageTimeZone.zone();
        return LocalDate.now(zone).atStartOfDay(zone).toInstant();
    }
}
