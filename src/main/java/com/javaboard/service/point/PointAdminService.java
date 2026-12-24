package com.javaboard.service.point;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.point.PointGrantRequest;
import com.javaboard.dto.point.PointGrantResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.FormerMemberAlias;
import com.javaboard.service.member.MemberLookup;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Points an administrator gives one member, e.g. to congratulate them (negative: takes them; the balance may go
 * negative). They expire like earned points, are audited without the reason, and the member is notified with it.
 * Works whether or not the point system is on.
 */
@Service
public class PointAdminService {

    private final UserRepository users;
    private final MemberLookup members;
    private final AdminAccounts admins;
    private final PointLedger ledger;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public PointAdminService(UserRepository users, MemberLookup members, AdminAccounts admins, PointLedger ledger,
                             CurrentAdmin currentAdmin, AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.users = users;
        this.members = members;
        this.admins = admins;
        this.ledger = ledger;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    @Transactional
    public PointGrantResult grant(PointGrantRequest request) {
        if (request.points() == 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "points", "0이 아닌 포인트를 입력하세요.");
        }
        var username = request.username() == null ? "" : request.username().strip();
        if (username.isEmpty() && request.memberId() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "username", "받을 회원의 닉네임이나 아이디를 입력하세요.");
        }
        var named = username.isEmpty() ? users.findById(request.memberId()).stream().toList() : members.named(username);
        if (named.size() > 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "username", MemberLookup.SAME_NAME);
        }
        var member = named.stream().findFirst()
                .filter(user -> user.getStatus() != MemberStatus.WITHDRAWN)
                .filter(user -> admins.of(user.getId()).map(admin -> admin.memberSide()).orElse(true))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "username", "회원을 찾을 수 없습니다."));
        var admin = currentAdmin.require();
        var reason = request.reason().strip();
        var entry = ledger.apply(new PointChange(member.getId(), PointEntryType.ADJUST, request.points(),
                PointReason.ADMIN_GRANT, String.valueOf(admin.getId()), null, reason, false, false)).orElseThrow();
        auditRecorder.recordAdminAction(AuditAction.POINT_GRANT, String.valueOf(member.getId()),
                "points=" + request.points());
        events.publishEvent(new PointGrantedEvent(member.getId(), admin.getUser().getId(), entry.getId(),
                request.points(), reason));
        return new PointGrantResult(username.isEmpty() ? FormerMemberAlias.masked(member.getUsername()) : username, request.points(), entry.getBalanceAfter());
    }
}
