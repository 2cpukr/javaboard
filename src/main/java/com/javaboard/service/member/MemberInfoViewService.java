package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.dto.member.MemberPrivateInfo;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An administrator asking to see one member whole, where the lists show them masked ({@link MemberMask}): the
 * member list (and its edit dialog) for members, the withdrawn list for withdrawn ones, each under its own menu.
 * Every request is audited ({@code MEMBER_INFO_VIEW}, {@code WITHDRAWN_MEMBER_INFO_VIEW}) with the member's id
 * only, so who saw whom and when can be checked later; the values themselves are never logged.
 */
@Service
public class MemberInfoViewService {

    private final MemberLookup members;
    private final UserProfileRepository profiles;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public MemberInfoViewService(MemberLookup members, UserProfileRepository profiles, CurrentAdmin currentAdmin,
                                 AuditRecorder auditRecorder) {
        this.members = members;
        this.profiles = profiles;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    /** A member not withdrawn (the member list); 404 for none, an administrator or a withdrawn member. */
    @Transactional
    public MemberPrivateInfo member(Long memberId) {
        return show(memberId, false, AuditAction.MEMBER_INFO_VIEW);
    }

    /** A withdrawn member (the withdrawn list); 404 for none, an administrator or a member not withdrawn. */
    @Transactional
    public MemberPrivateInfo withdrawn(Long memberId) {
        return show(memberId, true, AuditAction.WITHDRAWN_MEMBER_INFO_VIEW);
    }

    private MemberPrivateInfo show(Long memberId, boolean withdrawn, AuditAction action) {
        currentAdmin.require();
        var user = members.require(memberId);
        if ((user.getStatus() == MemberStatus.WITHDRAWN) != withdrawn) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다.");
        }
        var profile = profiles.findById(user.getId()).orElse(null);
        auditRecorder.recordAdminAction(action, String.valueOf(user.getId()));
        return new MemberPrivateInfo(user.getId(), user.getUsername(), profile != null ? profile.getNickname() : null,
                profile != null ? profile.getEmail() : null, user.getLastLoginIp());
    }
}
