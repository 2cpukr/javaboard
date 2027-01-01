package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.dto.member.MemberProfileView;
import com.javaboard.dto.member.ProfileForm;
import com.javaboard.dto.member.RegisterForm;
import com.javaboard.dto.member.WithdrawForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.member.level.LevelIconStore;
import com.javaboard.service.member.reauth.ReauthProof;
import com.javaboard.service.member.reauth.ReauthService;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

/**
 * What members do with their own account: sign up, change their profile (and a username generated at SNS sign-up)
 * and withdraw. SNS sign-up and links are {@link MemberSocialService}. Changes made by
 * administrators are {@link MemberAdminService}. Every change is audited in the same transaction, with the member as
 * actor and target.
 */
@Service
public class MemberSelfService {

    public static final String WRONG_PASSWORD = "비밀번호가 올바르지 않습니다.";
    public static final String PASSWORD_REQUIRED = "비밀번호를 입력하세요.";

    private final AccountService accountService;
    private final MemberLookup members;
    private final MemberAccountRules rules;
    private final ApplicationEventPublisher events;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final MemberConsentService consents;
    private final NicknameChangeLimit nicknameLimit;
    private final PasswordAttempts passwordAttempts;
    private final SiteRestrictions restrictions;

    public MemberSelfService(AccountService accountService, MemberLookup members, MemberAccountRules rules,
                             ApplicationEventPublisher events, AuditRecorder auditRecorder, DisplayTime displayTime,
                             MemberConsentService consents, NicknameChangeLimit nicknameLimit,
                             PasswordAttempts passwordAttempts, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.accountService = accountService;
        this.members = members;
        this.rules = rules;
        this.events = events;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.consents = consents;
        this.nicknameLimit = nicknameLimit;
        this.passwordAttempts = passwordAttempts;
    }

    /**
     * Creates an ACTIVE member. Usernames, emails and nicknames of withdrawn accounts stay taken, so a withdrawn
     * member cannot sign up again with them: a taken username or email is refused without saying which
     * ({@link AccountService#requireNewSignup}), a taken nickname (shown on posts anyway) next to its field.
     */
    @Transactional
    public User register(RegisterForm form) {
        restrictions.requireSignupOpen();
        accountService.requireNewSignup(form.getUsername(), form.getEmail(), form.getPassword());
        var user = createOwn(form).user();
        consents.recordSignup(user, form);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_REGISTER, user);
        events.publishEvent(new MemberRegisteredEvent(user.getId()));
        return user;
    }

    /**
     * The same sign-up sent at once can pass {@link AccountService#requireNewSignup} before the first one commits and
     * then meet the taken username or email in the account checks: that refusal too does not say which.
     */
    private AccountService.NewAccount createOwn(RegisterForm form) {
        try {
            return rules.createOwn(form.getUsername(), form.getPassword(), form.getNickname(), form.getEmail());
        } catch (BusinessException taken) {
            if (taken.getStatus() == HttpStatus.CONFLICT && ("username".equals(taken.getField()) || "email".equals(taken.getField()))) {
                throw new BusinessException(HttpStatus.CONFLICT, AccountService.SIGNUP_TAKEN);
            }
            throw taken;
        }
    }

    @Transactional(readOnly = true)
    public MemberProfileView profile(Long userId) {
        var user = members.requireActive(userId);
        var profile = rules.profile(user);
        return new MemberProfileView(user.getUsername(), profile.getNickname(), profile.getEmail(),
                displayTime.format(user.getCreatedAt()), user.hasPassword(), Boolean.TRUE.equals(user.getUsernameGenerated()),
                LevelIconStore.url(profile.getIconFile()), profile.isIconBanned(),
                nicknameLimit.nextChange(profile).orElse(null));
    }

    /**
     * The app's profile form: saves the nickname, email and (when given) a new password after checking the current
     * password. An account without a password (SNS sign-up) changes its nickname freely, but a new email or its first
     * password needs the member to have confirmed who they are once more ({@code reauth}, {@link ReauthService}).
     */
    @Transactional
    public void updateProfile(Long userId, ProfileForm form, ReauthProof reauth) {
        var user = members.requireActive(userId);
        var profile = rules.profile(user);
        if (user.hasPassword()) {
            requirePassword(user, form.getCurrentPassword(), "currentPassword", "/api/v1/me/profile");
        } else if (form.getNewPassword() != null || !Objects.requireNonNullElse(form.getEmail(), "").equals(Objects.requireNonNullElse(profile.getEmail(), ""))) {
            requireReauth(user, reauth);
        }
        change(user, profile, form.getNickname(), form.getEmail(), form.getNewPassword());
    }

    /** The nickname's row of the web's 내 정보, which needs no confirmation. */
    @Transactional
    public void changeNickname(Long userId, String nickname) {
        var user = members.requireActive(userId);
        var profile = rules.profile(user);
        change(user, profile, nickname, profile.getEmail(), null);
    }

    /**
     * A row of the web's 내 정보: saves the new email or password ({@code null} keeps what it was) of a member who
     * confirmed who they are in this session ({@code reauth}).
     *
     * @return whether the email is another one now
     */
    @Transactional
    public boolean updateProfile(Long userId, String email, String newPassword, ReauthProof reauth) {
        var user = members.requireActive(userId);
        requireReauth(user, reauth);
        var profile = rules.profile(user);
        return change(user, profile, profile.getNickname(), email == null ? profile.getEmail() : email, newPassword);
    }

    /**
     * Other sessions of the member end when the password changes; this one stays signed in. A new nickname waits out
     * {@link NicknameChangeLimit}. Nothing is audited when nothing changed. Returns whether the email changed.
     */
    private boolean change(User user, UserProfile profile, String nickname, String email, String newPassword) {
        nicknameLimit.requireAllowed(profile, nickname);
        var changed = rules.changeOwn(user, profile, nickname, email, newPassword);
        if (!changed.isEmpty()) {
            auditRecorder.recordMemberAction(AuditAction.MEMBER_UPDATE, user);
        }
        boolean emailChanged = changed.contains("email");
        if (emailChanged) {
            events.publishEvent(new MemberEmailChangedEvent(user.getId()));
        }
        return emailChanged;
    }

    /**
     * Withdraws the member after checking the password, or for an account without one the confirmation once more
     * ({@link ReauthService}) (soft delete):
     * the account turns WITHDRAWN, can no longer sign in, and its sessions end. The data (SNS links included) stays
     * until an administrator purges it; the connection at the SNS itself ends ({@link MemberLeavingEvent}).
     */
    @Transactional
    public void withdraw(Long userId, WithdrawForm form, ReauthProof reauth) {
        var user = confirmed(userId, form.getPassword(), reauth, "/my/withdraw");
        user.setStatus(MemberStatus.WITHDRAWN);
        user.setWithdrawnAt(Instant.now());
        auditRecorder.recordMemberAction(AuditAction.MEMBER_WITHDRAW, user);
        events.publishEvent(new MemberLeavingEvent(userId));
    }

    /**
     * Replaces the username generated at SNS sign-up with one the member chose; allowed once, and only for such an
     * account. The new username must be free (usernames of withdrawn accounts stay taken) and unlike the nickname,
     * which everyone sees. Returns the old username,
     * under which web sessions are still signed in ({@code UsernameChange} ends them).
     */
    @Transactional
    public String changeUsername(Long userId, String username) {
        var user = members.requireActive(userId);
        var old = user.getUsername();
        rules.requireUnlikeNickname(username, user);
        accountService.changeGeneratedUsername(user, username);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_USERNAME_CHANGE, user);
        return old;
    }

    /** {@link #changeUsername(Long, String)} for a member who proves again who they are, as {@link #requireConfirmed} asks. */
    @Transactional
    public String changeUsername(Long userId, String username, String password, ReauthProof reauth, String path) {
        confirmed(userId, password, reauth, path);
        return changeUsername(userId, username);
    }

    /**
     * Refuses (400, 429 while attempts are refused) unless the signed-in member proves again who they are: the password,
     * or the confirmation once more for an account without one ({@link ReauthService}). A stolen sign-in is not enough.
     */
    @Transactional
    public void requireConfirmed(Long userId, String password, ReauthProof reauth, String path) {
        confirmed(userId, password, reauth, path);
    }

    private User confirmed(Long userId, String password, ReauthProof reauth, String path) {
        var user = members.requireActive(userId);
        if (user.hasPassword()) {
            requirePassword(user, password, "password", path);
        } else {
            requireReauth(user, reauth);
        }
        return user;
    }

    /** The member confirmed who they are once more (400 {@link ReauthService#REQUIRED}). */
    private static void requireReauth(User user, ReauthProof reauth) {
        if (!reauth.confirmed(user.getId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, ReauthService.REQUIRED);
        }
    }

    /**
     * Confirms a sensitive change with the account's password (errors go to {@code passwordField}), under the sign-in
     * limits ({@link PasswordAttempts}; {@code path} names the page in the security log).
     */
    private void requirePassword(User user, String rawPassword, String passwordField, String path) {
        var origin = AuditRecorder.currentOrigin();
        passwordAttempts.check(user, rawPassword, passwordField, path, origin.ipAddress(), origin.userAgent());
    }
}
