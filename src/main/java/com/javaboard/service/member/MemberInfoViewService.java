package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.dto.member.MemberPrivateInfo;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * An administrator asking to see one member whole, where the lists show them masked ({@link MemberMask}): the
 * member list (and its edit dialog) for members, the withdrawn list for withdrawn ones, each under its own menu.
 * Every request is audited ({@code MEMBER_INFO_VIEW}, {@code MEMBER_INFO_EDIT_VIEW} for the edit dialog,
 * {@code WITHDRAWN_MEMBER_INFO_VIEW}) with the member's id only, so who saw whom and when can be checked later; the values themselves are never logged. How many members one
 * administrator may see is limited ({@link MemberInfoViewLimit}).
 */
@Service
public class MemberInfoViewService {

    private final MemberLookup members;
    private final UserProfileRepository profiles;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final MemberInfoViewLimit limit;
    private final PersonalViewPace pace;
    private final NewTransaction transaction;
    private final DisplayTime displayTime;

    public MemberInfoViewService(MemberLookup members, UserProfileRepository profiles, CurrentAdmin currentAdmin,
                                 AuditRecorder auditRecorder, MemberInfoViewLimit limit, PersonalViewPace pace,
                                 NewTransaction transaction, DisplayTime displayTime) {
        this.members = members;
        this.profiles = profiles;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.limit = limit;
        this.pace = pace;
        this.transaction = transaction;
        this.displayTime = displayTime;
    }

    /** A member not withdrawn (the member list); 404 for none, an administrator or a withdrawn member. */
    public MemberPrivateInfo member(Long memberId) {
        return show(memberId, false, AuditAction.MEMBER_INFO_VIEW);
    }

    /** {@link #member} for the edit dialog: recorded under a name of its own, saved or not. */
    public MemberPrivateInfo toEdit(Long memberId) {
        return show(memberId, false, AuditAction.MEMBER_INFO_EDIT_VIEW);
    }

    /** A withdrawn member (the withdrawn list); 404 for none, an administrator or a member not withdrawn. */
    public MemberPrivateInfo withdrawn(Long memberId) {
        return show(memberId, true, AuditAction.WITHDRAWN_MEMBER_INFO_VIEW);
    }

    /** The transaction ends before an excess is told, so the alert outlives the refusal and needs no second connection. */
    private MemberPrivateInfo show(Long memberId, boolean withdrawn, AuditAction action) {
        try {
            return transaction.get(() -> read(memberId, withdrawn, action));
        } catch (PersonalViewPace.Exceeded e) {
            pace.tell(e);
            throw e;
        }
    }

    private MemberPrivateInfo read(Long memberId, boolean withdrawn, AuditAction action) {
        var admin = currentAdmin.require();
        var user = members.require(memberId);
        if ((user.getStatus() == MemberStatus.WITHDRAWN) != withdrawn) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다.");
        }
        limit.check(admin, user.getId());
        var profile = profiles.findById(user.getId()).orElse(null);
        auditRecorder.recordAdminAction(action, String.valueOf(user.getId()));
        return new MemberPrivateInfo(user.getId(), user.getUsername(), profile != null ? profile.getNickname() : null,
                profile != null ? profile.getEmail() : null, user.getLastLoginIp(),
                displayTime.format(user.getLastLoginAt()), displayTime.format(user.getCreatedAt()), user.getMemberLevel());
    }
}
