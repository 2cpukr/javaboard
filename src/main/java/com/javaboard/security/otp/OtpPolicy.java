package com.javaboard.security.otp;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.exception.BusinessException;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangeCheck;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Who must enter an OTP code at sign-in. Site setting {@value #ADMIN_REQUIRED_KEY} (group 로그인, off on a new install)
 * makes it every administrator account except those a super administrator exempted ({@code admin_users.otp_exempt},
 * e.g. one who only handles reports); an administrator who set OTP up is asked anyway. It can be switched on only
 * while the server has the encryption key and the administrator switching it has OTP, so nobody locks the site out by
 * one click. Only a super administrator switches it on or off. {@code JAVABOARD_OTP_DISABLED=true} skips every OTP check (emergency, e.g. every phone lost).
 */
@Component
public class OtpPolicy implements SiteSettingDefinitions, SiteSettingChangeCheck {

    public static final String ADMIN_REQUIRED_KEY = "security.admin_otp_required";
    public static final String NO_KEY = "서버에 OTP 암호화 키(JAVABOARD_OTP_ENCRYPTION_KEY)가 없습니다.";
    public static final String ENROLL_FIRST = "먼저 본인 2단계 인증(OTP나 GitHub)을 등록하세요.";
    private static final Logger log = LoggerFactory.getLogger(OtpPolicy.class);

    private final CachedSetting<Boolean> adminRequired;
    private final UserRepository users;
    private final AdminUserRepository admins;
    private final OtpSecretCipher cipher;
    private final CurrentAdmin currentAdmin;
    private final boolean disabledOnServer;

    public OtpPolicy(SettingCache cache, UserRepository users, AdminUserRepository admins, OtpSecretCipher cipher,
                     CurrentAdmin currentAdmin, @Value("${javaboard.otp.disabled:false}") boolean disabledOnServer) {
        this.adminRequired = cache.of(ADMIN_REQUIRED_KEY,
                value -> Optional.of(Boolean.parseBoolean(value)), false);
        this.users = users;
        this.admins = admins;
        this.cipher = cipher;
        this.currentAdmin = currentAdmin;
        this.disabledOnServer = disabledOnServer;
    }

    @PostConstruct
    void warnWhenDisabled() {
        if (disabledOnServer) {
            log.warn("JAVABOARD_OTP_DISABLED is set: nobody is asked for an OTP code at sign-in");
        }
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.bool(ADMIN_REQUIRED_KEY, false,
                "관리자 2단계 인증 필수: 모든 관리자 계정이 로그인할 때 OTP 코드나 GitHub 계정으로 한 번 더 확인 (관리자 관리에서 "
                        + "\"OTP 없이 로그인\"으로 뺀 관리자는 제외, 켜려면 본인 2단계 인증 등록 필요, 최고 관리자만 바꿈)"));
    }

    /** Whether every administrator must use OTP now. */
    public boolean adminRequired() {
        return !disabledOnServer && adminRequired.get();
    }

    /** Whether this administrator must use OTP now (every administrator must, unless exempted). */
    public boolean requiredFor(AdminUser admin) {
        return adminRequired() && !admin.isOtpExempt();
    }

    /** {@link #requiredFor(AdminUser)} by {@code admin_users.id}. */
    @Transactional(readOnly = true)
    public boolean requiredFor(Long adminUserId) {
        return adminRequired() && admins.findById(adminUserId).map(admin -> !admin.isOtpExempt()).orElse(true);
    }

    public boolean disabledOnServer() {
        return disabledOnServer;
    }

    /** Whether this account must pass an OTP check before it is signed in. */
    @Transactional(readOnly = true)
    public boolean asksFor(DatabaseUserPrincipal principal) {
        if (disabledOnServer || principal.getAdminUserId() == null) {
            return false;
        }
        return requiredFor(principal.getAdminUserId()) || users.findById(principal.getUserId())
                .map(user -> Boolean.TRUE.equals(user.getTotpEnabled()) || user.githubLinked()).orElse(false);
    }

    /**
     * Whether the account's administrator side passes an OTP check, also while it signs in or is signed in as a member.
     * Its right password alone then does not clear the failed sign-ins ({@code LoginAttemptLimiter}): only the finished
     * second step does ({@link OtpSignIn#complete}), or codes could be guessed without end by typing the password between.
     */
    @Transactional(readOnly = true)
    public boolean guards(User user) {
        if (disabledOnServer) {
            return false;
        }
        return admins.findByUser_Id(user.getId())
                .map(admin -> requiredFor(admin) || Boolean.TRUE.equals(user.getTotpEnabled()) || user.githubLinked())
                .orElse(false);
    }

    @Override
    public void check(String key, String value) {
        if (!ADMIN_REQUIRED_KEY.equals(key)) {
            return;
        }
        var user = currentAdmin.requireSuperAdmin().getUser();
        if (!Boolean.parseBoolean(value)) {
            return;
        }
        if (user.githubLinked()) {
            return;
        }
        if (!cipher.available()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NO_KEY);
        }
        if (!Boolean.TRUE.equals(user.getTotpEnabled())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, ENROLL_FIRST);
        }
    }
}
