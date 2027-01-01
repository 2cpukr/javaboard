package com.javaboard.service.member.verification;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.EmailVerification;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.member.MailRequestLog;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MemberEmailChangedEvent;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.MemberRegisteredEvent;
import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.DurationText;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Email verification (가입 이메일 인증), while switched on and mail works ({@link EmailVerificationSettings}): a new
 * member (form or SNS) starts at level 1, waiting ({@code signup_pending}), and gets a link; opening it and confirming
 * verifies the email and raises the member to level 2. A member at level 2 who changes their email drops to level 1 until the new one is verified, however often it is corrected first;
 * a member at another level (set by an administrator) keeps it, and their link only verifies the email, so a member
 * held at level 1 cannot raise themselves. The link is confirmed with a button (POST), so mail scanners that open
 * links do not verify an address for whoever typed it. A member may ask for the mail again after a wait; a new email
 * gets its mail at once. Either way only so many verification mails go to a member a day ({@link MemberMailSettings}).
 */
@Service
public class EmailVerificationService implements AppliedLimits {

    /** Links that raise the member to level 2 when used. */
    static final String RAISING = "SIGNUP";
    /** Links that only verify the email. */
    static final String CONFIRMING = "EMAIL";
    public static final String PATH = "/verify-email";
    public static final String LINK_INVALID = "시간이 지났거나 이미 사용한 링크입니다. 내 정보에서 인증 메일을 다시 받으세요.";
    public static final String DAILY = "오늘은 인증 메일을 더 보낼 수 없습니다. 내일 다시 시도하세요.";
    public static final String NOT_NEEDED = "인증할 이메일이 없습니다.";

    private final EmailVerificationSettings settings;
    private final MemberMailSettings mails;
    private final EmailTokens tokens;
    private final UserProfileRepository profiles;
    private final MailService mailService;
    private final AuditRecorder auditRecorder;
    private final MailRequestLog requests;

    public EmailVerificationService(EmailVerificationSettings settings, MemberMailSettings mails, EmailTokens tokens,
                                    UserProfileRepository profiles,
                                    MailService mailService, AuditRecorder auditRecorder, MailRequestLog requests) {
        this.requests = requests;
        this.settings = settings;
        this.mails = mails;
        this.tokens = tokens;
        this.profiles = profiles;
        this.mailService = mailService;
        this.auditRecorder = auditRecorder;
    }

    /** Switched on and mail works. */
    public boolean active() {
        return settings.enabled() && mailService.available();
    }

    @EventListener
    public void onRegistered(MemberRegisteredEvent event) {
        start(event.userId(), true);
    }

    @EventListener
    public void onEmailChanged(MemberEmailChangedEvent event) {
        start(event.userId(), false);
    }

    /** The member's email still waits for verification (the 내 정보 notice), while verification is on. */
    @Transactional(readOnly = true)
    public boolean pending(Long userId) {
        return active() && profiles.findById(userId).filter(EmailVerificationService::unverified).isPresent();
    }

    /**
     * The email a member kept at level 1 still has to verify to be raised (a new member, or one who changed the email),
     * while verification is on. Empty for anyone whose level verifying would not change, although {@link #pending}.
     */
    @Transactional(readOnly = true)
    public Optional<String> awaited(Long userId) {
        return active() ? profiles.findById(userId).filter(EmailVerificationService::unverified)
                .filter(profile -> profile.getUser().isLevelWaitingForEmail()).map(UserProfile::getEmail) : Optional.empty();
    }

    /** Sends the mail again; 429 with {@link #waitMessage} or {@link #DAILY}, 400 when nothing waits for verification. */
    @Transactional
    public void resend(Long userId) {
        var profile = profiles.findById(userId).filter(found -> active() && unverified(found))
                .filter(found -> found.getUser().getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, NOT_NEEDED));
        var user = profile.getUser();
        if (sentToday(user) >= mails.verificationLimit()) {
            limited(user, profile);
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, DAILY);
        }
        if (!send(user, profile, mails.resendWait())) {
            limited(user, profile);
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,
                    waitMessage(tokens.waitLeft(user, purpose(user), mails.resendWait())));
        }
        profile.forgetEmailBounce();
    }

    /** Why the mail does not go again yet: one just went out, and when the next may (whole seconds, from a minute on whole minutes). */
    public static String waitMessage(Duration left) {
        long seconds = Math.max(1, left.plusMillis(999).toSeconds());
        var when = Duration.ofSeconds(seconds < 60 ? seconds : Math.ceilDiv(seconds, 60) * 60);
        return "방금 인증 메일을 보냈습니다. " + DurationText.format(when) + " 뒤에 다시 보낼 수 있습니다.";
    }

    /**
     * Whether the email a member just changed to got its mail: false when the day's mails were used up
     * ({@link #DAILY}), empty when it needs none.
     */
    @Transactional(readOnly = true)
    public Optional<Boolean> mailedTo(Long userId) {
        return active() ? profiles.findById(userId).filter(EmailVerificationService::unverified)
                .map(profile -> tokens.live(profile.getUser(), profile.getEmail(), List.of(RAISING, CONFIRMING))) : Optional.empty();
    }

    /** 429 with {@link #DAILY} when no more verification mails go to the member today. */
    void requireMailLeft(User user) {
        if (sentToday(user) >= mails.verificationLimit()) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, DAILY);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.feature(201, "메일", "가입 인증 메일 다시 보내기", AppliedLimit.PER_MEMBER,
                List.of(DurationText.format(mails.resendWait()) + " 1번", "하루 " + mails.verificationLimit() + "번"),
                AppliedLimit.UNTIL_THE_PERIOD_ENDS, MemberMailSettings.VERIFICATION_LIMIT.key()));
    }

    /** Whether the link still works (the confirm page). */
    @Transactional(readOnly = true)
    public boolean valid(String token) {
        return usable(token).isPresent();
    }

    /** Verifies the email of the link; 400 {@link #LINK_INVALID} when it no longer works. */
    @Transactional
    public void verify(String token) {
        var row = usable(token).filter(tokens::use)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, LINK_INVALID));
        var user = row.getUser();
        var profile = profiles.findById(user.getId()).orElseThrow();
        profile.setEmailVerified(true);
        profile.setEmailVerifiedAt(Instant.now());
        user.finishEmailWait();
        if (RAISING.equals(row.getPurpose()) && user.getMemberLevel() == MemberLevels.VISITOR) {
            user.changeMemberLevel(MemberLevels.NEW_MEMBER);
            auditRecorder.recordMemberAction(AuditAction.MEMBER_EMAIL_VERIFY, user, "level=" + MemberLevels.NEW_MEMBER);
        } else {
            auditRecorder.recordMemberAction(AuditAction.MEMBER_EMAIL_VERIFY, user);
        }
    }

    /** @param signup whether the member just signed up (or, {@code false}, changed the email of an account they had) */
    private void start(Long userId, boolean signup) {
        if (!active()) {
            return;
        }
        profiles.findById(userId).filter(EmailVerificationService::unverified).ifPresent(profile -> {
            var user = profile.getUser();
            boolean lowered = user.getMemberLevel() == MemberLevels.NEW_MEMBER;
            if (lowered && signup) {
                user.awaitSignupVerification(MemberLevels.VISITOR);
            } else if (lowered) {
                user.awaitChangedEmail(MemberLevels.VISITOR);
            }
            if (sentToday(user) >= mails.verificationLimit() || !send(user, profile, Duration.ZERO)) {
                limited(user, profile);
            }
        });
    }

    /** Verification mails sent to the member today, of both kinds. */
    private long sentToday(User user) {
        var since = tokens.startOfToday();
        return tokens.issuedSince(user, RAISING, since) + tokens.issuedSince(user, CONFIRMING, since);
    }

    /**
     * The link raises whoever waits for it, on the member ({@link User#isLevelWaitingForEmail}): neither correcting the
     * address once more nor asking again after the earlier links were cleaned up loses it.
     */
    private boolean send(User user, UserProfile profile, Duration wait) {
        var email = profile.getEmail();
        var lifetime = Duration.ofHours(settings.hours());
        return tokens.issue(user, purpose(user), email, lifetime, wait, mails.verificationLimit()).map(token -> {
            var mail = settings.mail(mailService.link(PATH + "?token=" + token));
            mailService.send(email, mail.subject(), mail.text(), Instant.now().plus(lifetime),
                    requests.sending(MailRequestKind.VERIFY_EMAIL, user.getId(), email));
            return true;
        }).orElse(false);
    }

    private static String purpose(User user) {
        return user.isLevelWaitingForEmail() ? RAISING : CONFIRMING;
    }

    /** Records a request a limit held back ({@link MailRequestLog}). */
    private void limited(User user, UserProfile profile) {
        requests.refused(MailRequestKind.VERIFY_EMAIL, user.getId(), profile.getEmail(), MailRequestResult.LIMITED);
    }

    private Optional<EmailVerification> usable(String token) {
        return tokens.usable(token, RAISING).or(() -> tokens.usable(token, CONFIRMING))
                .filter(row -> row.getUser().getStatus() == MemberStatus.ACTIVE)
                .filter(row -> profiles.findById(row.getUser().getId())
                        .map(profile -> row.getEmail().equals(profile.getEmail())).orElse(false));
    }

    private static boolean unverified(UserProfile profile) {
        return profile.getEmail() != null && !Boolean.TRUE.equals(profile.getEmailVerified());
    }
}
