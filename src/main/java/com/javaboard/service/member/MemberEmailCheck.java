package com.javaboard.service.member;

import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.service.block.EmailDomain;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Refuses (400 on {@code email}) an email a member types whose domain takes no mail, so a typing mistake after the
 * {@code @} shows at once: sign-up, SNS sign-up and the member's own page, web and app. What the DNS cannot tell is
 * let through, and so is a mistake that is another real domain. Controllers call it before the account service:
 * the DNS may take seconds, and a transaction would keep a database connection waiting for it.
 */
@Service
public class MemberEmailCheck {

    public static final String NO_MAIL = "메일을 받을 수 없는 주소입니다. 이메일 주소를 다시 확인하세요.";

    private final MailDomainLookup lookup;
    private final UserProfileRepository profiles;
    private final boolean enabled;

    MemberEmailCheck(MailDomainLookup lookup, UserProfileRepository profiles,
                     @Value("${javaboard.email-domain-check.enabled:true}") boolean enabled) {
        this.lookup = lookup;
        this.profiles = profiles;
        this.enabled = enabled;
    }

    /** A new member's email. */
    public void requireTakesMail(String email) {
        if (!enabled) {
            return;
        }
        var domain = EmailDomain.ofEmail(email);
        if (domain.isPresent() && lookup.ask(domain.get().name()) == MailDomainLookup.Answer.NO_MAIL) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "email", NO_MAIL);
        }
    }

    /** An SNS sign-up's email; the one the provider checked itself is not asked about. */
    public void requireTakesMail(SocialProfile profile, String email) {
        if (!MemberSocialService.vouchedFor(profile, email)) {
            requireTakesMail(email);
        }
    }

    /** The email of a member's own page; the one they already have stays allowed. */
    public void requireTakesMail(Long userId, String email) {
        if (enabled && !profiles.existsByUserIdAndEmail(userId, email)) {
            requireTakesMail(email);
        }
    }
}
