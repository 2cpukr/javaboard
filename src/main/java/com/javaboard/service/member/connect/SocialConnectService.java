package com.javaboard.service.member.connect;

import com.javaboard.domain.member.EmailVerification;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.member.recovery.AccountRecoveryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * The member's side of the mail of {@link SocialConnectMails}. Opening the link changes nothing (mail programs open links by
 * themselves): it is spent when the member comes back from the SNS, and then all at once the new SNS account takes the
 * place of every one linked before and the mailed address, which the link proved, becomes the account's verified email.
 * When the SNS account or the address is somebody else's nothing changes and the link keeps working. It stops working for
 * an account no longer an active member's.
 */
@Service
public class SocialConnectService {

    public static final String LINK_INVALID = "링크가 만료되었거나 이미 사용되었습니다. 관리자에게 새 메일을 부탁하세요.";

    /** A link that works: the mail it came with, the SNS it is for and whose account it is. */
    public record Opened(Long mailId, String provider, String nickname, Instant joinedAt) {
    }

    private final SocialConnectMails mails;
    private final EmailVerificationRepository verifications;
    private final EmailTokens tokens;
    private final UserProfileRepository profiles;
    private final AccountRecoveryService recovery;
    private final MemberLookup members;
    private final AccountService accounts;
    private final MemberSocialService socials;

    public SocialConnectService(SocialConnectMails mails, EmailVerificationRepository verifications, EmailTokens tokens,
                                UserProfileRepository profiles,
                                AccountRecoveryService recovery, MemberLookup members, AccountService accounts,
                                MemberSocialService socials) {
        this.mails = mails;
        this.verifications = verifications;
        this.tokens = tokens;
        this.profiles = profiles;
        this.recovery = recovery;
        this.members = members;
        this.accounts = accounts;
        this.socials = socials;
    }

    /** The mailed link, while it works. */
    @Transactional(readOnly = true)
    public Optional<Opened> open(String token) {
        return tokens.usable(token, mails.purposes()).flatMap(this::opened);
    }

    /** The same link by its mail's id, which the session keeps while the member is at the SNS. */
    @Transactional(readOnly = true)
    public Optional<Opened> open(Long mailId) {
        return usable(mailId).flatMap(this::opened);
    }

    /**
     * Connects the SNS account; the member's id to sign in as. 400 {@link #LINK_INVALID}, 409
     * {@link MemberSocialService#IDENTITY_TAKEN}, or 409 on {@code email} when somebody took the address meanwhile.
     */
    @Transactional
    public Long connect(Long mailId, SocialProfile profile) {
        var mail = usable(mailId).filter(found -> SocialConnectMails.provider(found).equals(profile.provider()))
                .orElseThrow(SocialConnectService::invalid);
        var userId = mail.getUser().getId();
        members.hold(userId);
        if (!tokens.use(mail)) {
            throw invalid();
        }
        var user = mail.getUser();
        var account = profiles.findById(userId).orElseThrow(SocialConnectService::invalid);
        accounts.changeEmail(account, mail.getEmail());
        account.setEmailVerified(true);
        account.setEmailVerifiedAt(Instant.now());
        user.finishEmailWait();
        socials.replaceLink(user, profile);
        return userId;
    }

    private Optional<EmailVerification> usable(Long mailId) {
        return verifications.findById(mailId)
                .filter(mail -> mails.purposes().contains(mail.getPurpose()) && mail.getVerifiedAt() == null
                        && mail.getExpiresAt().isAfter(Instant.now()))
                .filter(mail -> recovery.recoverable(mail.getUser()));
    }

    private Optional<Opened> opened(EmailVerification mail) {
        return Optional.of(mail).filter(found -> recovery.recoverable(found.getUser()))
                .flatMap(found -> profiles.findById(found.getUser().getId()))
                .map(profile -> new Opened(mail.getId(), SocialConnectMails.provider(mail), profile.getNickname(), mail.getUser().getCreatedAt()));
    }

    private static BusinessException invalid() {
        return new BusinessException(HttpStatus.BAD_REQUEST, LINK_INVALID);
    }
}
