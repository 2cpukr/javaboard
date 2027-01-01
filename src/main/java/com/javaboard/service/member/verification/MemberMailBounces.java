package com.javaboard.service.member.verification;

import com.javaboard.domain.mail.MailBounce;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.mail.bounce.MailBouncedEvent;
import com.javaboard.service.member.MemberSelfService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Mails to members that came back ({@link MailBouncedEvent}, 사용자 결정 2027-01-01 "안되는 이유 파악해서 처리해야지"): the
 * reason is kept on the member while the email stays the one it came back from ({@link UserProfile#emailBounced}), the
 * member is told once ({@link MemberMailBouncedEvent}) and, while the email waits for verification, reads on 마이페이지
 * what is wrong with it. Who never finished signing up puts the address right there, without the password: nothing was
 * ever proven of the old one. Nobody else is told, least of all the pages that find an account.
 */
@Service
public class MemberMailBounces {

    /** What came back, for the member. {@code fixable}: the address is put right in the notice itself. */
    public record Notice(MailBounce bounce, String email, boolean fixable) {

        /** The address is right, its mailbox only has no room: the mail is worth sending again. */
        public boolean full() {
            return bounce == MailBounce.MAILBOX_FULL;
        }
    }

    private final UserProfileRepository profiles;
    private final EmailVerificationService verification;
    private final MemberSelfService members;
    private final ApplicationEventPublisher events;

    public MemberMailBounces(UserProfileRepository profiles, EmailVerificationService verification, MemberSelfService members,
                             ApplicationEventPublisher events) {
        this.profiles = profiles;
        this.verification = verification;
        this.members = members;
        this.events = events;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onBounced(MailBouncedEvent event) {
        profiles.findByEmail(event.email()).filter(profile -> profile.getUser().getStatus() == MemberStatus.ACTIVE).ifPresent(profile -> {
            boolean known = profile.getEmailBounce() == event.bounce();
            profile.emailBounced(event.bounce(), Instant.now());
            if (!known) {
                events.publishEvent(new MemberMailBouncedEvent(profile.getUserId(), event.bounce()));
            }
        });
    }

    /** Why the mail the member waits for did not come; empty when none came back, or the email waits for nothing. */
    @Transactional(readOnly = true)
    public Optional<Notice> notice(Long userId) {
        return profiles.findById(userId).filter(profile -> profile.getEmailBounce() != null && verification.pending(userId))
                .map(profile -> new Notice(profile.getEmailBounce(), profile.getEmail(), fixable(profile)));
    }

    /**
     * Puts the address right from the notice and has the mail sent to it; the same address typed again only sends the
     * mail again. 400 for a member whose address is changed on 내 정보 (with the password), 429 when no more mails go out today.
     */
    @Transactional
    public void fix(Long userId, String email) {
        var profile = profiles.findById(userId).filter(MemberMailBounces::fixable)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "내 정보에서 이메일을 바꿔 주세요."));
        if (email.equals(profile.getEmail())) {
            verification.resend(userId);
            return;
        }
        verification.requireMailLeft(profile.getUser());
        members.updateProfile(userId, email, null, confirmed -> true);
    }

    private static boolean fixable(UserProfile profile) {
        return profile.getEmailBounce() != null && profile.getEmailBounce() != MailBounce.MAILBOX_FULL
                && profile.getUser().isSignupPending() && !Boolean.TRUE.equals(profile.getEmailVerified())
                && profile.getEmailVerifiedAt() == null;
    }
}
