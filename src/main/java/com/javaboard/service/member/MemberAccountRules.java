package com.javaboard.service.member;

import com.javaboard.dto.common.NicknameLook;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.block.BlockedEmailDomains;
import com.javaboard.service.wordfilter.WordFilter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The rules a member account follows whoever writes it, the member (sign-up, own page) or an administrator (member
 * management): username, email and nickname free (409), and a new nickname free of the nickname banned words. Field
 * formats are the same annotations on every form ({@code @UsernameField}, {@code @NicknameField}, {@code @EmailField}).
 * Emails members type themselves ({@link #createOwn}, {@link #changeOwn}, {@link #requireOwnEmail}: sign-up, SNS
 * sign-up, their own page) must also avoid the blocked email domains ({@link BlockedEmailDomains}); administrators'
 * member management may use them. Whether a member's domain takes mail at all is asked before the transaction
 * ({@link MemberEmailCheck}). Runs inside the caller's transaction.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class MemberAccountRules {

    private final AccountService accountService;
    private final UserProfileRepository profileRepository;
    private final WordFilter wordFilter;
    private final BlockedEmailDomains blockedEmailDomains;
    private final NicknameLengthLimit nicknameLength;

    public MemberAccountRules(AccountService accountService, UserProfileRepository profileRepository, WordFilter wordFilter,
                              BlockedEmailDomains blockedEmailDomains, NicknameLengthLimit nicknameLength) {
        this.nicknameLength = nicknameLength;
        this.accountService = accountService;
        this.profileRepository = profileRepository;
        this.wordFilter = wordFilter;
        this.blockedEmailDomains = blockedEmailDomains;
    }

    /** {@link #create} for a member signing up: the email must not be of a blocked domain (400 on {@code email}). */
    public AccountService.NewAccount createOwn(String username, String rawPassword, String nickname, String email) {
        requireOwnEmail(email);
        return create(username, rawPassword, nickname, email);
    }

    /**
     * {@link #change} for a member's own page: a new email must not be of a blocked domain; an email kept as it was
     * stays allowed even when its domain was blocked later.
     */
    public Set<String> changeOwn(User user, UserProfile profile, String nickname, String email, String newPassword) {
        if (!email.equals(profile.getEmail())) {
            requireOwnEmail(email);
        }
        return change(user, profile, nickname, email, newPassword);
    }

    /** Refuses (400 on {@code email}) an email a member types of a blocked domain. */
    public void requireOwnEmail(String email) {
        blockedEmailDomains.requireAllowed(email);
    }

    /** Whether a member may use the email as their own (not of a blocked domain). */
    public boolean allowsOwnEmail(String email) {
        return !blockedEmailDomains.isBlocked(email);
    }

    /** Refuses (400 on {@code nickname}) a nickname longer than the site's limit or with a banned word. */
    public void requireAllowedNickname(String nickname) {
        if (NicknameLook.hasHiddenCharacter(nickname)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", NicknameLook.HIDDEN_MESSAGE);
        }
        nicknameLength.requireFits(nickname);
        wordFilter.requireAllowedNickname(nickname);
    }

    public boolean allowsNickname(String nickname) {
        return !NicknameLook.hasHiddenCharacter(nickname) && nicknameLength.fits(nickname) && wordFilter.findInNickname(nickname).isEmpty();
    }

    public AccountService.NewAccount create(String username, String rawPassword, String nickname, String email) {
        requireAllowedNickname(nickname);
        return accountService.create(username, rawPassword, nickname, email, AccountService.NICKNAME_TAKEN);
    }

    /**
     * Saves the nickname, the email and, when given, a new password; returns the names of what changed (nickname,
     * email, password), empty when nothing did. Only a new nickname is checked against the length limit and the banned
     * words, so a member whose old one became too long or banned can still change other things.
     */
    public Set<String> change(User user, UserProfile profile, String nickname, String email, String newPassword) {
        var changed = new LinkedHashSet<String>();
        if (!nickname.equals(profile.getNickname())) {
            requireAllowedNickname(nickname);
        }
        if (accountService.changeNickname(profile, nickname)) {
            changed.add("nickname");
        }
        if (accountService.changeEmail(profile, email)) {
            changed.add("email");
        }
        if (newPassword != null) {
            accountService.changePassword(user, newPassword);
            changed.add("password");
        }
        return changed;
    }

    /** The member's profile (nickname, email); 404 when the account has none. */
    public UserProfile profile(User user) {
        return profileRepository.findById(user.getId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원 정보를 찾을 수 없습니다."));
    }
}
