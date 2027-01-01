package com.javaboard.service.member.recovery;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.member.MailRequestLog;
import com.javaboard.service.mail.MailTrack;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.verification.MailTemplates;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.DurationText;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Finding a username and asking for a password reset link (bean {@code accountRecovery} for the templates). Both go
 * only to the email of an active member account (administrators recover through another administrator) and only when
 * the member has verified it (가입 이메일 인증, or the SNS provider vouched for it at SNS sign-up), so an address typed
 * wrong or someone else's never recovers an account; it works while mail is set up ({@link #available()}), also with
 * email verification switched off for new members (then only addresses verified before or by SNS recover). The pages
 * answer the same whether or not anything was sent, so nobody learns who is a member. Each send is an
 * {@code email_verifications} row (purpose {@link #FIND_USERNAME} or {@link #PASSWORD_RESET}); an account gets at
 * most one mail of each kind per wait and only so many a day ({@link MemberMailSettings}). A reset link holds a random token whose SHA-256 alone is
 * stored; it works once, for {@link MemberMailSettings#passwordResetLifetime()}, and only the newest one does.
 */
@Service("accountRecovery")
public class AccountRecoveryService implements AppliedLimits {

    public static final String FIND_USERNAME = "FIND_USERNAME";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final String RESET_PATH = "/reset-password";

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final AdminAccounts adminAccounts;
    private final EmailTokens tokens;
    private final MailService mailService;
    private final MailTemplates templates;
    private final MemberMailSettings mails;
    private final MailRequestLog requests;

    public AccountRecoveryService(UserRepository userRepository, UserProfileRepository profileRepository,
                                  AdminAccounts adminAccounts,
                                  EmailTokens tokens, MailService mailService, MailTemplates templates,
                                  MemberMailSettings mails, MailRequestLog requests) {
        this.requests = requests;
        this.mails = mails;
        this.templates = templates;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.adminAccounts = adminAccounts;
        this.tokens = tokens;
        this.mailService = mailService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        return List.of(limit(203, "아이디 찾기 메일", mails.findUsernameLimit(), MemberMailSettings.FIND_USERNAME_LIMIT.key()),
                limit(204, "비밀번호 재설정 메일", mails.passwordResetLimit(), MemberMailSettings.PASSWORD_RESET_LIMIT.key()));
    }

    private AppliedLimit limit(int order, String mail, int perDay, String key) {
        return AppliedLimit.feature(order, "메일", mail, AppliedLimit.PER_MEMBER,
                List.of(DurationText.format(mails.resendWait()) + " 1번", "하루 " + perDay + "번"),
                "그 기간에는 다시 보내지 않음", key);
    }

    /** Whether the recovery pages work: mail is set up (only verified emails recover, {@link #recoversWith}). */
    public boolean available() {
        return mailService.available();
    }

    /** The member's email is this one and verified: the only address recovery mails go to and its links work for. */
    public static boolean recoversWith(UserProfile profile, String email) {
        return email.equals(profile.getEmail()) && Boolean.TRUE.equals(profile.getEmailVerified());
    }

    /** Whether the member could ask for a password reset link by themselves now, a first password included. */
    public boolean canReset(User user, UserProfile profile) {
        return available() && profile.getEmail() != null && recoversWith(profile, profile.getEmail()) && recoverable(user);
    }

    /** Mails the username of the member with this email, if there is one; every request is recorded ({@link MailRequestLog}). */
    @Transactional
    public void sendUsername(String email) {
        if (!available() || email == null) {
            return;
        }
        var profile = profileRepository.findByEmail(email);
        var account = profile.map(UserProfile::getUser);
        var user = profile.filter(found -> recoversWith(found, email)).map(UserProfile::getUser).filter(this::recoverable);
        if (user.isEmpty()) {
            requests.refused(MailRequestKind.FIND_USERNAME, account.map(User::getId).orElse(null), email,
                    MailRequestResult.NO_MEMBER);
            return;
        }
        var member = user.get();
        if (tokens.issue(member, FIND_USERNAME, email, mails.resendWait(), mails.resendWait(),
                mails.findUsernameLimit()).isEmpty()) {
            requests.refused(MailRequestKind.FIND_USERNAME, member.getId(), email, MailRequestResult.LIMITED);
            return;
        }
        send(email, templates.mail(MailTemplates.Kind.FIND_USERNAME, Map.of(MailTemplates.USERNAME, member.getUsername(),
                        MailTemplates.LOGIN_LINK, mailService.link("/login"))), null,
                requests.sending(MailRequestKind.FIND_USERNAME, member.getId(), email));
    }

    /**
     * Mails a password reset link when the username and the (verified) email belong to the same member; every request
     * is recorded ({@link MailRequestLog}), with the account when the username names one.
     */
    @Transactional
    public void sendResetLink(String username, String email) {
        if (!available() || username == null || email == null) {
            return;
        }
        var account = userRepository.findByUsername(username);
        var user = account.filter(this::recoverable).filter(found -> profileRepository.findById(found.getId())
                .map(profile -> recoversWith(profile, email)).orElse(false));
        if (user.isEmpty()) {
            requests.refused(MailRequestKind.PASSWORD_RESET, account.map(User::getId).orElse(null), email,
                    MailRequestResult.NO_MEMBER);
            return;
        }
        var lifetime = mails.passwordResetLifetime();
        var token = tokens.issue(user.get(), PASSWORD_RESET, email, lifetime, mails.resendWait(), mails.passwordResetLimit());
        if (token.isEmpty()) {
            requests.refused(MailRequestKind.PASSWORD_RESET, user.get().getId(), email, MailRequestResult.LIMITED);
            return;
        }
        send(email, templates.mail(MailTemplates.Kind.PASSWORD_RESET, Map.of(
                        MailTemplates.RESET_LINK, mailService.link(RESET_PATH + "?token=" + token.get()),
                        MailTemplates.HOURS, String.valueOf(lifetime.toHours()))), Instant.now().plus(lifetime),
                requests.sending(MailRequestKind.PASSWORD_RESET, user.get().getId(), email));
    }

    /**
     * An account whose recovery mails are sent and links work: an active member, not an administrator (an administrator
     * that is also a member too: a mailed link must not reset an administrator password; a dismissed appointee may).
     */
    public boolean recoverable(User user) {
        return user.getStatus() == MemberStatus.ACTIVE && adminAccounts.of(user.getId())
                .map(admin -> admin.managedAsMember()).orElse(true);
    }

    /** Queues a filled-in mail; {@code expiresAt} drops it when its link would no longer work (null: never). */
    private void send(String email, MailTemplates.Mail mail, Instant expiresAt, MailTrack track) {
        mailService.send(email, mail.subject(), mail.text(), expiresAt, track);
    }
}
