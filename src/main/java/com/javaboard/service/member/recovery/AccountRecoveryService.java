package com.javaboard.service.member.recovery;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.verification.MailTemplates;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.DurationText;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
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
 * most one mail of each kind per {@link #RESEND_WAIT} and {@link EmailTokens#MAX_PER_DAY} a day. A reset link holds a random token whose SHA-256 alone is
 * stored; it works once, for {@link #RESET_LINK_LIFETIME}, and only the newest one does.
 */
@Service("accountRecovery")
public class AccountRecoveryService implements AppliedLimits {

    public static final String FIND_USERNAME = "FIND_USERNAME";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final Duration RESET_LINK_LIFETIME = Duration.ofHours(1);
    static final Duration RESEND_WAIT = Duration.ofMinutes(1);
    public static final String RESET_PATH = "/reset-password";

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final AdminAccounts adminAccounts;
    private final EmailTokens tokens;
    private final MailService mailService;
    private final MailTemplates templates;

    public AccountRecoveryService(UserRepository userRepository, UserProfileRepository profileRepository,
                                  AdminAccounts adminAccounts,
                                  EmailTokens tokens, MailService mailService, MailTemplates templates) {
        this.templates = templates;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.adminAccounts = adminAccounts;
        this.tokens = tokens;
        this.mailService = mailService;
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.fixed(203, "메일", "아이디·비밀번호 찾기 메일", AppliedLimit.PER_MEMBER,
                List.of(DurationText.format(RESEND_WAIT) + " 1번",
                        "종류마다 하루 " + EmailTokens.MAX_PER_DAY + "번"), "그 기간에는 다시 보내지 않음"));
    }

    /** Whether the recovery pages work: mail is set up (only verified emails recover, {@link #recoversWith}). */
    public boolean available() {
        return mailService.available();
    }

    /** The member's email is this one and verified: the only address recovery mails go to and its links work for. */
    public static boolean recoversWith(UserProfile profile, String email) {
        return email.equals(profile.getEmail()) && Boolean.TRUE.equals(profile.getEmailVerified());
    }

    /** Mails the username of the member with this email, if there is one. */
    @Transactional
    public void sendUsername(String email) {
        if (!available() || email == null) {
            return;
        }
        profileRepository.findByEmail(email).filter(profile -> recoversWith(profile, email))
                .map(profile -> profile.getUser()).filter(this::recoverable)
                .filter(user -> tokens.issue(user, FIND_USERNAME, email, RESEND_WAIT, RESEND_WAIT).isPresent())
                .ifPresent(user -> send(email, templates.mail(MailTemplates.Kind.FIND_USERNAME, Map.of(
                        MailTemplates.USERNAME, user.getUsername(), MailTemplates.LOGIN_LINK, mailService.link("/login"))),
                        null));
    }

    /** Mails a password reset link when the username and the (verified) email belong to the same member. */
    @Transactional
    public void sendResetLink(String username, String email) {
        if (!available() || username == null || email == null) {
            return;
        }
        userRepository.findByUsername(username).filter(this::recoverable)
                .filter(user -> profileRepository.findById(user.getId())
                        .map(profile -> recoversWith(profile, email)).orElse(false))
                .flatMap(user -> tokens.issue(user, PASSWORD_RESET, email, RESET_LINK_LIFETIME, RESEND_WAIT))
                .ifPresent(token -> send(email, templates.mail(MailTemplates.Kind.PASSWORD_RESET, Map.of(
                        MailTemplates.RESET_LINK, mailService.link(RESET_PATH + "?token=" + token),
                        MailTemplates.HOURS, String.valueOf(RESET_LINK_LIFETIME.toHours()))),
                        Instant.now().plus(RESET_LINK_LIFETIME)));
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
    private void send(String email, MailTemplates.Mail mail, Instant expiresAt) {
        mailService.send(email, mail.subject(), mail.text(), expiresAt);
    }
}
