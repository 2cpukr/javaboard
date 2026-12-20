package com.javaboard.service.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.dto.admin.AdminStandingRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A super administrator changes another administrator's role (ADMIN ↔ SUPER_ADMIN) and whether it is active
 * (user decision 2026-12-20). Registered administrators and super administrators only: an appointed administrator
 * is dismissed and appointed again instead, and nobody changes their own account (no lock-out). The acting super
 * administrator stays, so the site always keeps one. A changed role ends the account's open sessions on their next
 * request ({@code SessionAccountGuard.roleChanged}); an inactive one can no longer use the admin area at all.
 */
@Service
public class AdminStandingService {

    private final AdminUserRepository adminUserRepository;
    private final AdminPermissionService permissions;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public AdminStandingService(AdminUserRepository adminUserRepository, AdminPermissionService permissions,
                                CurrentAdmin currentAdmin, AuditRecorder auditRecorder) {
        this.adminUserRepository = adminUserRepository;
        this.permissions = permissions;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    @Transactional
    public void change(Long adminUserId, AdminStandingRequest request) {
        var actor = currentAdmin.requireSuperAdmin();
        var target = adminUserRepository.findById(adminUserId)
                .filter(admin -> admin.getUser().getStatus() != MemberStatus.WITHDRAWN && !admin.managedAsMember())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "관리자 계정을 찾을 수 없습니다."));
        if (target.getId().equals(actor.getId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "자기 계정의 역할·활성은 바꿀 수 없습니다.");
        }
        if (target.isAppointed()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "회원에서 지정한 관리자는 해제하거나 다시 지정합니다.");
        }
        if (target.getAdminRole() != request.role()) {
            if (request.role() == AdminRole.SUPER_ADMIN) {
                // A super administrator has every menu and always signs in with a second step.
                target.setOtpExempt(false);
                permissions.revokeAll(target.getId());
            }
            target.setAdminRole(request.role());
        }
        target.setIsActive(request.active());
        auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_STANDING, String.valueOf(target.getId()),
                "role=" + request.role().name() + ", active=" + request.active());
    }
}
