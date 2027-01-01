package com.javaboard.service.member.connect;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.common.Masked;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.dto.member.AdminSocialMailView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MailRequestLog;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.verification.MailTemplates;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * The mail an administrator sends to a member who lost the SNS account they signed in with (they left the SNS, often long
 * ago, and its mailbox went with it): a link to the new address the member told, with which they connect another SNS
 * account ({@link SocialConnectService}). Whoever opens that link becomes the owner of the account, so the administrator
 * makes sure first that it is the member, the link works once and for {@link #LIFETIME}, only the newest one does, and
 * both the sending and the taking back are audited (never the address). Nothing about the account changes until the link
 * is used.
 */
@Service
public class SocialConnectMails {

    public static final String PURPOSE = "SOCIAL_CONNECT";
    public static final String PATH = "/connect-sns";
    public static final Duration LIFETIME = Duration.ofHours(24);
    static final int PER_DAY = 10;
    public static final String NO_MAIL = "메일 서버가 설정되지 않아 보낼 수 없습니다.";
    public static final String NO_PROVIDER = "켜진 SNS 로그인이 없어 보낼 수 없습니다.";
    public static final String NOT_ACTIVE = "차단한 회원에게는 보낼 수 없습니다.";
    public static final String EMAIL_TAKEN = "이미 다른 계정이 쓰는 이메일입니다. 회원이 새 SNS로 따로 가입했다면 그 계정을 탈퇴 회원 메뉴에서 "
            + "완전 삭제한 뒤 보내세요.";
    public static final String TOO_MANY = "이 회원에게 오늘 보낼 수 있는 만큼 모두 보냈습니다. 내일 다시 보내세요.";

    private final MemberLookup members;
    private final UserProfileRepository profiles;
    private final EmailVerificationRepository verifications;
    private final EmailTokens tokens;
    private final MailService mailService;
    private final MailTemplates templates;
    private final MailRequestLog requests;
    private final SocialProviders providers;
    private final DisplayTime displayTime;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public SocialConnectMails(MemberLookup members, UserProfileRepository profiles, EmailVerificationRepository verifications,
                              EmailTokens tokens, MailService mailService, MailTemplates templates, MailRequestLog requests,
                              SocialProviders providers, DisplayTime displayTime, CurrentAdmin currentAdmin,
                              AuditRecorder auditRecorder) {
        this.members = members;
        this.profiles = profiles;
        this.verifications = verifications;
        this.tokens = tokens;
        this.mailService = mailService;
        this.templates = templates;
        this.requests = requests;
        this.providers = providers;
        this.displayTime = displayTime;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    /** Whether a mail can go to the member and the one whose link still works, its address partly hidden. */
    @Transactional(readOnly = true)
    public AdminSocialMailView view(Long memberId) {
        var user = members.requireChangeable(memberId);
        return verifications.findFirstByUserAndPurposeAndVerifiedAtIsNullAndExpiresAtAfterOrderByIdDesc(user, PURPOSE, Instant.now())
                .map(sent -> new AdminSocialMailView(problem(user), Masked.email(sent.getEmail()),
                        displayTime.formatMinutes(sent.getExpiresAt())))
                .orElseGet(() -> new AdminSocialMailView(problem(user), null, null));
    }

    /** Mails a new link to {@code email}; the links sent before stop working. */
    @Transactional
    public AdminSocialMailView send(Long memberId, String email) {
        currentAdmin.require();
        var user = members.lockChangeable(memberId);
        var problem = problem(user);
        if (problem != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, problem);
        }
        if (profiles.findByEmail(email).filter(owner -> !owner.getUserId().equals(user.getId())).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "email", EMAIL_TAKEN);
        }
        // No wait between two: an administrator who mistyped the address sends again at once.
        var token = tokens.issue(user, PURPOSE, email, LIFETIME, Duration.ZERO, PER_DAY)
                .orElseThrow(() -> new BusinessException(HttpStatus.TOO_MANY_REQUESTS, TOO_MANY));
        var until = Instant.now().plus(LIFETIME);
        var mail = templates.mail(MailTemplates.Kind.SOCIAL_CONNECT, Map.of(
                MailTemplates.CONNECT_LINK, mailService.link(PATH + "?token=" + token),
                MailTemplates.HOURS, String.valueOf(LIFETIME.toHours())));
        mailService.send(email, mail.subject(), mail.text(), until,
                requests.sending(MailRequestKind.SOCIAL_CONNECT, user.getId(), email));
        auditRecorder.recordAdminAction(AuditAction.MEMBER_SOCIAL_MAIL_SEND, String.valueOf(user.getId()));
        return new AdminSocialMailView(null, email, displayTime.formatMinutes(until));
    }

    /** The link sent before stops working (a wrong address); nothing happens when there is none. */
    @Transactional
    public AdminSocialMailView cancel(Long memberId) {
        currentAdmin.require();
        var user = members.lockChangeable(memberId);
        if (verifications.useAll(user, PURPOSE, Instant.now()) > 0) {
            auditRecorder.recordAdminAction(AuditAction.MEMBER_SOCIAL_MAIL_CANCEL, String.valueOf(user.getId()));
        }
        return new AdminSocialMailView(problem(user), null, null);
    }

    private String problem(User user) {
        return !mailService.available() ? NO_MAIL : providers.enabled().isEmpty() ? NO_PROVIDER
                : user.getStatus() != MemberStatus.ACTIVE ? NOT_ACTIVE : null;
    }
}
