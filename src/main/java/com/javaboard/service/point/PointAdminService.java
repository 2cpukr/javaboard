package com.javaboard.service.point;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.point.PointBalance;
import com.javaboard.dto.point.PointGrantRequest;
import com.javaboard.dto.point.PointGrantResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Points an administrator gives one member or administrator (the top one too), e.g. to congratulate them (negative:
 * takes them; the balance may go negative). They expire like earned points, are audited without the reason, and the member is notified with it.
 * Works whether or not the point system is on.
 */
@Service
public class PointAdminService {

    private final UserRepository users;
    private final MemberLookup members;
    private final MemberDisplayNames names;
    private final AdminAccounts admins;
    private final PointLedger ledger;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public PointAdminService(UserRepository users, MemberLookup members, MemberDisplayNames names,
                             AdminAccounts admins, PointLedger ledger,
                             CurrentAdmin currentAdmin, AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.users = users;
        this.members = members;
        this.names = names;
        this.admins = admins;
        this.ledger = ledger;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** Refuses a nickname points cannot be given to. */
    @Transactional(readOnly = true)
    public void requireReceiver(String nickname) {
        receiver(members.byNickname(nickname));
    }

    /** What the member (by nickname or, without one, by id) has before points are given or taken; null when none can be. */
    @Transactional(readOnly = true)
    public PointBalance balance(String nickname, Long memberId) {
        return new PointBalance(taking(named(nickname == null ? "" : nickname.strip(), memberId)).map(User::getPoints).orElse(null));
    }

    private Optional<User> named(String nickname, Long memberId) {
        return !nickname.isEmpty() ? members.byNickname(nickname)
                : memberId != null ? users.findById(memberId) : Optional.empty();
    }

    /** The one found, if points can be given to them. */
    private Optional<User> taking(Optional<User> found) {
        return found.filter(user -> user.getStatus() != MemberStatus.WITHDRAWN)
                .filter(user -> admins.of(user.getId()).map(admin -> admin.takesPoints()).orElse(true));
    }

    private User receiver(Optional<User> found) {
        return taking(found)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "nickname", MemberLookup.NOBODY));
    }

    @Transactional
    public PointGrantResult grant(PointGrantRequest request) {
        if (request.points() == 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "points", "0이 아닌 포인트를 입력하세요.");
        }
        var nickname = request.nickname() == null ? "" : request.nickname().strip();
        if (nickname.isEmpty() && request.memberId() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", "닉네임을 입력하세요.");
        }
        var member = receiver(named(nickname, request.memberId()));
        var admin = currentAdmin.require();
        var reason = request.reason().strip();
        var entry = ledger.apply(new PointChange(member.getId(), PointEntryType.ADJUST, request.points(),
                PointReason.ADMIN_GRANT, String.valueOf(admin.getId()), null, reason, false, false)).orElseThrow();
        auditRecorder.recordAdminAction(AuditAction.POINT_GRANT, String.valueOf(member.getId()),
                "points=" + request.points());
        events.publishEvent(new PointGrantedEvent(member.getId(), admin.getUser().getId(), entry.getId(),
                request.points(), reason));
        return new PointGrantResult(nickname.isEmpty() ? names.masked(member) : nickname, request.points(), entry.getBalanceAfter());
    }
}
