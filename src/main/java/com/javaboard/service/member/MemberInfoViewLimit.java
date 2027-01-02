package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.BlockAlertSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * How many members one administrator may see whole, on the member lists ({@link MemberInfoViewService}) and the log
 * screens ({@link LogPersonalViewService}, where a row without a member counts by itself): {@code per-hour} (30) within an hour
 * and {@code per-day} (240) within 24 hours, members and withdrawn ones together, super administrators too
 * ({@link PersonalViewPace}, counted from the administrators' audit log).
 * The numbers are read from the server's environment only and are on no screen that changes them: whoever holds a super
 * administrator's account could loosen a site setting first.
 */
@Component
public class MemberInfoViewLimit implements AppliedLimits, AdminAlertLinkSource, BlockAlertSource {

    private static final List<String> ACTIONS =
            List.of(AuditAction.MEMBER_INFO_VIEW.name(), AuditAction.MEMBER_INFO_EDIT_VIEW.name(),
                    AuditAction.WITHDRAWN_MEMBER_INFO_VIEW.name(), AuditAction.LOG_MEMBER_VIEW.name(), AuditAction.LOG_ADDRESS_VIEW.name());
    private static final PersonalViewPace.Subject SUBJECT = new PersonalViewPace.Subject("", "회원 정보는 관리자마다", "명",
            "회원 정보 조회", "본인이 한 일이 아니면 계정을 빼앗긴 것일 수 있으니 '관리자 관리'에서 그 관리자의 활성을 끄고, "
            + "누구의 정보를 봤는지 '관리자 감사 로그'에서 확인하세요.");

    private final AdminAuditLogRepository logs;
    private final AdminAccounts admins;
    private final PersonalViewPace pace;
    private final PersonalViewPace.Most most;

    public MemberInfoViewLimit(AdminAuditLogRepository logs, AdminAccounts admins, PersonalViewPace pace,
                               @Value("${javaboard.admin.member-info-views.per-hour:30}") int perHour,
                               @Value("${javaboard.admin.member-info-views.per-day:240}") int perDay) {
        if (perHour < 1 || perDay < 1) {
            throw new IllegalStateException("javaboard.admin.member-info-views.per-hour and per-day must be 1 or more");
        }
        this.logs = logs;
        this.admins = admins;
        this.pace = pace;
        this.most = new PersonalViewPace.Most(perHour, perDay);
    }

    /** Refuses (429) one more member (their id, or a log row without one) than allowed; the caller's transaction writes the audit row counted next time. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void check(AdminUser admin, Object target) {
        admins.hold(admin);
        var user = admin.getUser();
        pace.check(SUBJECT, most, admin.getId(), user.getUsername(), target,
                since -> logs.findTargetsLastSeen(user.getId(), ACTIONS, since));
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.server(220, "관리자 화면", "정보를 조회한 회원 수(탈퇴 회원, 로그 화면 포함)", AppliedLimit.PER_ADMIN,
                most.texts(SUBJECT), "회원 정보 조회만 거절, 시간이 지나면 풀림"));
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(PersonalViewPace.KIND, "audit-logs", "/admin/audit-logs", "관리자 감사 로그 보기"));
    }

    @Override
    public Set<String> blockAlertKinds() {
        return Set.of(PersonalViewPace.KIND);
    }
}
