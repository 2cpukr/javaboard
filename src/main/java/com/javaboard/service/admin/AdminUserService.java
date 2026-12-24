package com.javaboard.service.admin;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.admin.AdminUserAppointRequest;
import com.javaboard.dto.admin.AdminUserCreateRequest;
import com.javaboard.dto.admin.AdminUserUpdateRequest;
import com.javaboard.dto.admin.AdminUserView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Admin account management. Listing needs the admin users menu; creating, appointing and deleting require an
 * active SUPER_ADMIN. Three kinds: the super administrator (protected: never deleted, only its owner edits it),
 * administrators registered here, and members appointed administrators. Both ADMIN kinds are members too
 * ({@code AdminRole.alsoMember}): they use the site as members and the admin area through its own sign-in.
 * Deleting a registered administrator is a soft delete (the user is marked WITHDRAWN and the admin record
 * deactivated, so audit log links stay intact); dismissing an appointee deactivates the admin record and leaves the
 * member as it was. Either way the admin menu permissions are dropped. A super administrator can let an ADMIN sign in
 * without OTP even while every administrator must use it ({@code otp_exempt}, e.g. one who only handles reports).
 */
@Service
public class AdminUserService {

    private final AdminUserRepository adminUserRepository;
    private final AdminProfiles profiles;
    private final AccountService accountService;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final AdminPermissionService permissions;
    private final MemberLookup members;
    private final ApplicationEventPublisher events;

    public AdminUserService(AdminUserRepository adminUserRepository, AdminProfiles profiles,
                            AccountService accountService, CurrentAdmin currentAdmin, AuditRecorder auditRecorder,
                            DisplayTime displayTime, AdminPermissionService permissions, MemberLookup members,
                            ApplicationEventPublisher events) {
        this.events = events;
        this.adminUserRepository = adminUserRepository;
        this.profiles = profiles;
        this.accountService = accountService;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.permissions = permissions;
        this.members = members;
    }

    /** Admin accounts that are not deleted, oldest first. */
    @Transactional(readOnly = true)
    public List<AdminUserView> findAll() {
        // A dismissed appointee is a member again, not a listed administrator.
        var admins = adminUserRepository.findAllByUser_StatusNotOrderByIdAsc(MemberStatus.WITHDRAWN).stream()
                .filter(admin -> !admin.managedAsMember()).toList();
        var byUserId = profiles.byUserId(admins.stream().map(admin -> admin.getUser().getId()).toList());
        return admins.stream().map(admin -> toView(admin, byUserId.get(admin.getUser().getId()))).toList();
    }

    @Transactional
    public AdminUserView create(AdminUserCreateRequest request) {
        currentAdmin.requireSuperAdmin();
        // Usernames of deleted (withdrawn) accounts are never reused.
        var account = profiles.create(request.username(), request.password(), request.nickname(), request.email());
        var admin = new AdminUser(account.user(), AdminRole.ADMIN);
        admin.setOtpExempt(request.otpExempt());
        admin = adminUserRepository.save(admin);

        auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_CREATE, String.valueOf(admin.getId()));
        return toView(admin, account.profile());
    }

    /**
     * Makes an ACTIVE member an administrator (ADMIN, no menu permissions yet: the super administrator gives them on
     * the permission screen). The member keeps signing in to the site as before; the admin area takes the same id and
     * password at its own sign-in. A dismissed appointee is appointed again on the same admin record.
     */
    @Transactional
    public AdminUserView appoint(AdminUserAppointRequest request) {
        currentAdmin.requireSuperAdmin();
        return appoint(members.byNickname(request.nickname())
                .filter(candidate -> candidate.getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "nickname", MemberLookup.NOBODY)),
                request.otpExempt());
    }

    /** {@link #appoint(AdminUserAppointRequest)} for an ACTIVE account already found. */
    @Transactional
    public AdminUserView appoint(User user, boolean otpExempt) {
        currentAdmin.requireSuperAdmin();
        var existing = adminUserRepository.findByUser_Id(user.getId());
        if (existing.isPresent() && !existing.get().managedAsMember()) {
            throw new BusinessException(HttpStatus.CONFLICT, "nickname", "이미 관리자인 계정입니다.");
        }
        var admin = existing.orElseGet(() -> new AdminUser(user, AdminRole.ADMIN));
        admin.setAdminRole(AdminRole.ADMIN);
        admin.setAppointed(true);
        admin.setIsActive(true);
        admin.setOtpExempt(otpExempt);
        admin = adminUserRepository.save(admin);

        auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_APPOINT, String.valueOf(admin.getId()));
        return toView(admin, profiles.of(user).orElse(null));
    }

    /** Changes the nickname and the email, and the password when one is given. The username and role cannot be changed. */
    @Transactional
    public AdminUserView update(Long adminUserId, AdminUserUpdateRequest request) {
        var actor = currentAdmin.requireSuperAdmin();
        var target = findLive(adminUserId);
        if (isProtected(target) && !target.getId().equals(actor.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "보호된 관리자 계정(슈퍼 관리자)은 본인만 수정할 수 있습니다.");
        }

        var user = target.getUser();
        var profile = profiles.save(user, request.nickname(), request.email());
        if (request.password() != null) {
            // Other sessions of this account end on their next request; the editor's own session stays.
            accountService.changePassword(user, request.password());
        }
        if (request.otpExempt() != null) {
            if (request.otpExempt() && isProtected(target)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "otpExempt", "슈퍼 관리자는 OTP를 뺄 수 없습니다.");
            }
            target.setOtpExempt(request.otpExempt());
        }

        auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_UPDATE, String.valueOf(target.getId()));
        return toView(target, profile);
    }

    @Transactional
    public void delete(Long adminUserId) {
        var actor = currentAdmin.requireSuperAdmin();
        var target = findLive(adminUserId);
        if (isProtected(target)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "보호된 관리자 계정(슈퍼 관리자)은 삭제할 수 없습니다.");
        }
        if (target.getId().equals(actor.getId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "자기 자신의 계정은 삭제할 수 없습니다.");
        }

        target.setIsActive(false);
        target.setOtpExempt(false);
        permissions.revokeAll(target.getId());
        events.publishEvent(new AdministratorRemovedEvent(target.getUser().getId()));
        if (target.isAppointed()) {
            // Back to a plain member: the account, its posts and its member sign-in stay.
            auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_DISMISS, String.valueOf(target.getId()));
            return;
        }
        var user = target.getUser();
        user.setStatus(MemberStatus.WITHDRAWN);
        user.setWithdrawnAt(Instant.now());

        auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_DELETE, String.valueOf(target.getId()));
    }

    private AdminUser findLive(Long adminUserId) {
        return adminUserRepository.findById(adminUserId)
                .filter(admin -> admin.getUser().getStatus() != MemberStatus.WITHDRAWN && !admin.managedAsMember())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "관리자 계정을 찾을 수 없습니다."));
    }

    static boolean isProtected(AdminUser admin) {
        return admin.getAdminRole() == AdminRole.SUPER_ADMIN;
    }

    private AdminUserView toView(AdminUser admin, UserProfile profile) {
        var user = admin.getUser();
        boolean active = Boolean.TRUE.equals(admin.getIsActive()) && user.getStatus() == MemberStatus.ACTIVE;
        return new AdminUserView(admin.getId(), user.getUsername(), profile == null ? null : profile.getNickname(),
                AdminProfiles.needsNickname(user, profile), profile == null ? null : profile.getEmail(), admin.getAdminRole().name(), active,
                isProtected(admin), displayTime.format(admin.getCreatedAt()),
                displayTime.format(user.getLastLoginAt()), user.getLastLoginIp(), Boolean.TRUE.equals(user.getTotpEnabled()),
                user.githubLinked(), admin.isOtpExempt(), isProtected(admin) ? "SUPER" : admin.isAppointed() ? "APPOINTED" : "REGISTERED");
    }
}
