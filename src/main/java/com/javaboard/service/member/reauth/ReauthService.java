package com.javaboard.service.member.reauth;

import com.javaboard.service.member.verification.MailSubjects;
import com.javaboard.dto.member.ReauthOptions;
import com.javaboard.dto.member.SocialLinkView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.member.SocialAccountQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Optional;

/**
 * Confirming once more who is at the keyboard (본인 재확인) before an account without a password (SNS sign-up) changes
 * its email, sets its first password or withdraws: typing the username proved nothing to someone holding a stolen
 * sign-in. The member signs in again with one of their linked SNS accounts, or, when that is not possible (the SNS
 * account is gone), types a code mailed to their verified email; with neither they ask an administrator. A
 * confirmation lasts {@link #LIFETIME}: on the web in the browser's session ({@code security/ReauthSession}), in the
 * app as a one-time ticket the next request carries ({@code reauthTicket}).
 */
@Service
public class ReauthService {

    public static final Duration LIFETIME = Duration.ofMinutes(10);
    static final String CODE_PURPOSE = "REAUTH";
    static final String TICKET_KIND = "reauth";
    static final Duration CODE_WAIT = Duration.ofMinutes(1);
    public static final String REQUIRED = "본인 확인이 필요합니다. 연동한 SNS로 다시 로그인하거나 이메일로 받은 확인 코드를 입력하세요.";
    public static final String NO_EMAIL = "인증된 이메일이 없어 확인 코드를 보낼 수 없습니다. 연동한 SNS로 다시 로그인하거나 관리자에게 문의하세요.";
    public static final String CODE_WAIT_MESSAGE = "지금은 확인 코드를 보낼 수 없습니다(1분에 한 번). 잠시 후 다시 시도하세요.";
    public static final String CODE_INVALID = "확인 코드가 맞지 않거나 만료되었습니다. 코드를 다시 받으세요.";

    private final MemberLookup members;
    private final UserProfileRepository profiles;
    private final SocialAccountQueryService socialAccounts;
    private final MemberSocialService social;
    private final EmailTokens tokens;
    private final MailService mail;
    private final AppSignInCodeService tickets;
    private final MailSubjects subjects;

    public ReauthService(MemberLookup members, UserProfileRepository profiles, SocialAccountQueryService socialAccounts,
                         MemberSocialService social, EmailTokens tokens, MailService mail, AppSignInCodeService tickets,
                         MailSubjects subjects) {
        this.subjects = subjects;
        this.members = members;
        this.profiles = profiles;
        this.socialAccounts = socialAccounts;
        this.social = social;
        this.tokens = tokens;
        this.mail = mail;
        this.tickets = tickets;
    }

    /** Whether the member needs it (no password) and the ways open to them: linked SNS that work, a verified email. */
    @Transactional(readOnly = true)
    public ReauthOptions options(Long userId) {
        var user = members.requireActive(userId);
        var providers = socialAccounts.links(userId).stream().filter(link -> link.linked() && link.available())
                .map(SocialLinkView::provider).toList();
        return new ReauthOptions(!user.hasPassword(), providers, verifiedEmail(userId).isPresent() && mail.available());
    }

    /** Mails a code to the member's verified email; 400 {@link #NO_EMAIL}, 429 {@link #CODE_WAIT_MESSAGE}. */
    @Transactional
    public void sendCode(Long userId) {
        var user = members.requireActive(userId);
        var email = verifiedEmail(userId).filter(found -> mail.available())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, NO_EMAIL));
        var code = tokens.issueCode(user, CODE_PURPOSE, email, LIFETIME, CODE_WAIT)
                .orElseThrow(() -> new BusinessException(HttpStatus.TOO_MANY_REQUESTS, CODE_WAIT_MESSAGE));
        mail.send(email, subjects.subject(MailSubjects.Kind.REAUTH), "회원 정보를 바꾸거나 탈퇴하려면 아래 코드를 입력하세요. 코드는 "
                + LIFETIME.toMinutes() + "분 동안 한 번만 쓸 수 있습니다.\n\n확인 코드: " + code
                + "\n\n직접 요청하지 않았다면 누군가 내 계정에 로그인했을 수 있습니다. 비밀번호를 정하거나 관리자에게 알리세요.",
                java.time.Instant.now().plus(LIFETIME));
    }

    /** Spends the member's mailed code (sent to the email they still have); 400 {@link #CODE_INVALID} otherwise. */
    @Transactional
    public void confirmCode(Long userId, String code) {
        var email = verifiedEmail(userId).orElse(null);
        boolean spent = tokens.usable(EmailTokens.normalizeCode(code), CODE_PURPOSE)
                .filter(found -> found.getUser().getId().equals(userId) && found.getEmail().equals(email))
                .filter(tokens::use).isPresent();
        if (!spent) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, CODE_INVALID);
        }
    }

    /** Whether the SNS account the member just signed in with is one linked to them. */
    @Transactional(readOnly = true)
    public boolean linkedTo(Long userId, SocialProfile profile) {
        var resolution = social.resolve(profile);
        return resolution.outcome() == MemberSocialService.Outcome.LINKED && userId.equals(resolution.userId());
    }

    /** A one-time ticket for the app's next request ({@link #LIFETIME}). */
    @Transactional
    public String ticket(Long userId) {
        return tickets.issueTicket(userId, TICKET_KIND, LIFETIME);
    }

    /** Spends an app ticket; whether it was the member's and still good. */
    @Transactional
    public boolean takeTicket(Long userId, String ticket) {
        return tickets.takeTicket(ticket, TICKET_KIND).filter(userId::equals).isPresent();
    }

    private Optional<String> verifiedEmail(Long userId) {
        return profiles.findById(userId).filter(profile -> Boolean.TRUE.equals(profile.getEmailVerified()))
                .map(profile -> profile.getEmail()).filter(email -> email != null && !email.isBlank());
    }
}
