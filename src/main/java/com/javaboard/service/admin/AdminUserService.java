package com.javaboard.service.admin;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.admin.AdminUserAppointRequest;
import com.javaboard.dto.admin.AdminUserCreateRequest;
import com.javaboard.dto.admin.AdminUserUpdateRequest;
import com.javaboard.dto.admin.AdminUserView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    private static final String NICKNAME_IS_USED = "아이디가 다른 회원의 닉네임과 같아 사용할 수 없습니다.";

    private final AdminUserRepository adminUserRepository;
    private final UserProfileRepository profileRepository;
    private final AccountService accountService;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final AdminPermissionService permissions;
    private final UserRepository userRepository;

    public AdminUserService(AdminUserRepository adminUserRepository, UserProfileRepository profileRepository,
                            AccountService accountService, CurrentAdmin currentAdmin, AuditRecorder auditRecorder,
                            DisplayTime displayTime, AdminPermissionService permissions, UserRepository userRepository) {
        this.adminUserRepository = adminUserRepository;
        this.profileRepository = profileRepository;
        this.accountService = accountService;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.permissions = permissions;
        this.userRepository = userRepository;
    }

    /** Admin accounts that are not deleted, oldest first. */
    @Transactional(readOnly = true)
    public List<AdminUserView> findAll() {
        // A dismissed appointee is a member again, not a listed administrator.
        var admins = adminUserRepository.findAllByUser_StatusNotOrderByIdAsc(MemberStatus.WITHDRAWN).stream()
                .filter(admin -> !admin.managedAsMember()).toList();
        Map<Long, String> emails = new HashMap<>();
        profileRepository.findAllById(admins.stream().map(admin -> admin.getUser().getId()).toList())
                .forEach(profile -> emails.put(profile.getUserId(), profile.getEmail()));
        return admins.stream().map(admin -> toView(admin, emails.get(admin.getUser().getId()))).toList();
    }

    @Transactional
    public AdminUserView create(AdminUserCreateRequest request) {
        currentAdmin.requireSuperAdmin();
        // The username doubles as the nickname; usernames of deleted (withdrawn) accounts are never reused.
        var user = accountService.create(request.username(), request.password(), request.username(), request.email(),
                NICKNAME_IS_USED).user();
        var admin = new AdminUser(user, AdminRole.ADMIN);
        admin.setOtpExempt(request.otpExempt());
        admin = adminUserRepository.save(admin);

        auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_CREATE, String.valueOf(admin.getId()));
        return toView(admin, request.email());
    }

    /**
     * Makes an ACTIVE member an administrator (ADMIN, no menu permissions yet: the super administrator gives them on
     * the permission screen). The member keeps signing in to the site as before; the admin area takes the same id and
     * password at its own sign-in. A dismissed appointee is appointed again on the same admin record.
     */
    @Transactional
    public AdminUserView appoint(AdminUserAppointRequest request) {
        currentAdmin.requireSuperAdmin();
        var user = userRepository.findByUsername(request.username())
                .filter(candidate -> candidate.getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "username", "회원을 찾을 수 없습니다."));
        var existing = adminUserRepository.findByUser_Id(user.getId());
        if (existing.isPresent() && !existing.get().managedAsMember()) {
            throw new BusinessException(HttpStatus.CONFLICT, "username", "이미 관리자인 계정입니다.");
        }
        var admin = existing.orElseGet(() -> new AdminUser(user, AdminRole.ADMIN));
        admin.setAdminRole(AdminRole.ADMIN);
        admin.setAppointed(true);
        admin.setIsActive(true);
        admin.setOtpExempt(request.otpExempt());
        admin = adminUserRepository.save(admin);

        auditRecorder.recordAdminAction(AuditAction.ADMIN_USER_APPOINT, String.valueOf(admin.getId()));
        var email = profileRepository.findById(user.getId()).map(profile -> profile.getEmail()).orElse(null);
        return toView(admin, email);
    }

    /** Changes the email, and the password when one is given. The username and role cannot be changed. */
    @Transactional
    public AdminUserView update(Long adminUserId, AdminUserUpdateRequest request) {
        var actor = currentAdmin.requireSuperAdmin();
        var target = findLive(adminUserId);
        if (isProtected(target) && !target.getId().equals(actor.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "보호된 관리자 계정(슈퍼 관리자)은 본인만 수정할 수 있습니다.");
        }

        var user = target.getUser();
        var profile = profileRepository.findById(user.getId()).orElse(null);
        if (profile == null) {
            // Accounts created outside this screen (e.g. the seeded admin) may have no profile yet.
            accountService.requireEmailFree(request.email());
            accountService.createProfile(user, user.getUsername(), request.email(),
                    "아이디가 다른 회원의 닉네임과 같아 이메일을 저장할 수 없습니다.");
        } else {
            accountService.changeEmail(profile, request.email());
        }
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
        return toView(target, request.email());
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

    private AdminUserView toView(AdminUser admin, String email) {
        var user = admin.getUser();
        boolean active = Boolean.TRUE.equals(admin.getIsActive()) && user.getStatus() == MemberStatus.ACTIVE;
        return new AdminUserView(admin.getId(), user.getUsername(), email, admin.getAdminRole().name(), active,
                isProtected(admin), displayTime.format(admin.getCreatedAt()),
                displayTime.format(user.getLastLoginAt()), user.getLastLoginIp(), Boolean.TRUE.equals(user.getTotpEnabled()),
                user.githubLinked(), admin.isOtpExempt(), isProtected(admin) ? "SUPER" : admin.isAppointed() ? "APPOINTED" : "REGISTERED");
    }
}
