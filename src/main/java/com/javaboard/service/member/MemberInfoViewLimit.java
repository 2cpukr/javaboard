package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.system.AdminAlerts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How many members one administrator may see whole ({@link MemberInfoViewService}): {@code per-hour} (30) within an hour
 * and {@code per-day} (240) within 24 hours, members and withdrawn ones together, super administrators too. A stolen
 * administrator account could otherwise read every member's email in seconds. Counted from the audit log, so a restart
 * or another server does not start it over; seeing the same member again within the period takes nothing.
 * The numbers are read from the server's environment only and are on no screen that changes them: whoever holds a super
 * administrator's account could loosen a site setting first. Going over raises the admin alert {@value #KIND}.
 */
@Component
public class MemberInfoViewLimit implements AppliedLimits {

    public static final String KIND = "MEMBER_INFO_VIEW_LIMIT";
    /** One administrator's going over the same period is alerted at most this often by this server. */
    static final Duration ALERT_GAP = Duration.ofMinutes(10);
    private static final List<String> ACTIONS =
            List.of(AuditAction.MEMBER_INFO_VIEW.name(), AuditAction.WITHDRAWN_MEMBER_INFO_VIEW.name());

    private record Period(String key, String name, Duration length, int most) {

        String text() {
            return name + " " + String.format("%,d", most) + "명";
        }
    }

    /** The refusal, carrying what {@link #tell} alerts of once the refused transaction has ended. */
    static final class Exceeded extends BusinessException {

        private final String key;
        private final String username;
        private final String limit;

        private Exceeded(AdminUser admin, Period period, String again) {
            super(HttpStatus.TOO_MANY_REQUESTS, "회원 정보는 관리자마다 " + period.text() + "까지 볼 수 있습니다. "
                    + again + "부터 다시 볼 수 있습니다.");
            this.key = period.key() + ":" + admin.getId();
            this.username = admin.getUser().getUsername();
            this.limit = period.text();
        }
    }

    private final AdminAuditLogRepository logs;
    private final AdminAccounts admins;
    private final AdminAlerts alerts;
    private final DisplayTime displayTime;
    private final Period hour;
    private final Period day;
    private final Map<String, Instant> told = new ConcurrentHashMap<>();

    public MemberInfoViewLimit(AdminAuditLogRepository logs, AdminAccounts admins, AdminAlerts alerts,
                               DisplayTime displayTime,
                               @Value("${javaboard.admin.member-info-views.per-hour:30}") int perHour,
                               @Value("${javaboard.admin.member-info-views.per-day:240}") int perDay) {
        if (perHour < 1 || perDay < 1) {
            throw new IllegalStateException("javaboard.admin.member-info-views.per-hour and per-day must be 1 or more");
        }
        this.logs = logs;
        this.admins = admins;
        this.alerts = alerts;
        this.displayTime = displayTime;
        this.hour = new Period("hour", "1시간", Duration.ofHours(1), perHour);
        this.day = new Period("day", "하루", Duration.ofDays(1), perDay);
    }

    /**
     * Refuses (429) when the administrator has seen as many other members as one of the periods allows. Holds the
     * administrator's row until the caller's transaction ends, which writes the audit row counted next time: requests
     * sent at the same moment wait for each other instead of all counting the same.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void check(AdminUser admin, Long memberId) {
        admins.hold(admin);
        var now = Instant.now();
        var seen = logs.findTargetsLastSeen(admin.getUser().getId(), ACTIONS, now.minus(day.length()));
        // The day first: when both are used up, its wait is the longer one.
        for (var period : List.of(day, hour)) {
            var since = now.minus(period.length());
            var within = seen.stream().filter(target -> !target.getLastSeen().isBefore(since)).toList();
            if (within.size() < period.most()
                    || within.stream().anyMatch(target -> target.getTargetId().equals(String.valueOf(memberId)))) {
                continue;
            }
            // There is room again when all but most - 1 of them have left the period.
            var frees = within.stream().map(AdminAuditLogRepository.TargetLastSeen::getLastSeen).sorted()
                    .skip(within.size() - period.most()).findFirst().orElse(now).plus(period.length());
            throw new Exceeded(admin, period, displayTime.formatMinutes(frees.plusSeconds(59)));
        }
    }

    /** Alerts administrators of a refusal. Called after its transaction, so the alert is kept and no lock is held. */
    void tell(Exceeded refusal) {
        var now = Instant.now();
        var due = new boolean[1];
        told.compute(refusal.key, (key, last) -> {
            due[0] = last == null || !last.plus(ALERT_GAP).isAfter(now);
            return due[0] ? now : last;
        });
        if (due[0]) {
            alerts.raise(KIND, refusal.key, "회원 정보 조회 한도 넘음 (" + refusal.username + ")",
                    "관리자 " + refusal.username + " 계정이 회원 정보 조회 한도(" + refusal.limit + ")를 넘겨 정보 조회가 막혔습니다. "
                            + "본인이 한 일이 아니면 계정을 빼앗긴 것일 수 있으니 '관리자 관리'에서 그 관리자의 활성을 끄고, "
                            + "누구의 정보를 봤는지 '관리자 감사 로그'에서 확인하세요.");
        }
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.server(220, "관리자 화면", "정보를 조회한 회원 수(탈퇴 회원 포함)", AppliedLimit.PER_ADMIN,
                List.of(hour.text(), day.text()), "회원 정보 조회만 거절, 시간이 지나면 풀림"));
    }
}
