package com.javaboard.security.otp;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Sets an administrator's OTP up, turns it off and resets it: setting up checks a code from the new secret before
 * saving it with a new set of recovery codes; turning off needs a current code and is refused while OTP is required; a
 * super administrator may reset anyone's (a lost phone), after which OTP is set up again at sign-in when required.
 * Each is audited in the same transaction.
 */
@Service
public class OtpAccounts {

    public static final String WRONG_CODE = "OTP 코드가 올바르지 않습니다.";
    public static final String REQUIRED = "관리자 OTP 필수 설정이 켜져 있어 해제할 수 없습니다.";

    private final AdminUserRepository admins;
    private final TotpCodes totp;
    private final OtpCredentials credentials;
    private final OtpPolicy policy;
    private final AuditRecorder auditRecorder;
    private final CurrentAdmin currentAdmin;

    public OtpAccounts(AdminUserRepository admins, TotpCodes totp, OtpCredentials credentials, OtpPolicy policy,
                       AuditRecorder auditRecorder, CurrentAdmin currentAdmin) {
        this.admins = admins;
        this.totp = totp;
        this.credentials = credentials;
        this.policy = policy;
        this.auditRecorder = auditRecorder;
        this.currentAdmin = currentAdmin;
    }

    /**
     * Saves {@code secret} as the signed-in administrator's OTP when {@code typed} is its current code, replacing any
     * earlier one; the new recovery codes (shown once), or empty for a wrong code.
     */
    @Transactional
    public Optional<List<String>> enable(String secret, String typed) {
        var admin = currentAdmin.require();
        var step = totp.matchingStep(secret, typed, Instant.now());
        if (step.isEmpty()) {
            return Optional.empty();
        }
        var codes = credentials.save(admin.getUser().getId(), secret, step.getAsLong());
        auditRecorder.recordAdminAction(AuditAction.ADMIN_OTP_ENABLE, String.valueOf(admin.getId()));
        return Optional.of(codes);
    }

    /** Turns the signed-in administrator's OTP off with a current code (or a recovery code). */
    @Transactional
    public void disable(String typed) {
        var admin = currentAdmin.require();
        if (policy.requiredFor(admin)) {
            throw new BusinessException(HttpStatus.CONFLICT, REQUIRED);
        }
        if (credentials.verify(admin.getUser().getId(), typed) == OtpCredentials.Result.WRONG) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "code", WRONG_CODE);
        }
        credentials.clear(admin.getUser().getId());
        auditRecorder.recordAdminAction(AuditAction.ADMIN_OTP_DISABLE, String.valueOf(admin.getId()));
    }

    /** A super administrator clears an administrator's OTP and recovery codes. */
    @Transactional
    public void reset(Long adminUserId) {
        currentAdmin.requireSuperAdmin();
        var target = admins.findById(adminUserId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "관리자 계정을 찾을 수 없습니다."));
        credentials.clear(target.getUser().getId());
        auditRecorder.recordAdminAction(AuditAction.ADMIN_OTP_RESET, String.valueOf(adminUserId));
    }
}
