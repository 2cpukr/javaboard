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
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The rules a member account follows whoever writes it, the member (sign-up, own page) or an administrator (member
 * management): username, email and nickname free (409), and a new nickname free of the nickname banned words and unlike
 * the username and the site's own names ({@link ReservedName}). Field
 * formats are the same annotations on every form ({@code @UsernameField}, {@code @NicknameField}, {@code @EmailField}).
 * Emails members type themselves ({@link #createOwn}, {@link #changeOwn}, {@link #requireOwnEmail}: sign-up, SNS
 * sign-up, their own page) must also avoid the blocked email domains ({@link BlockedEmailDomains}); administrators'
 * member management may use them. Whether a member's domain takes mail at all is asked before the transaction
 * ({@link MemberEmailCheck}). Runs inside the caller's transaction.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class MemberAccountRules {

    /** A nickname is shown on every post, a username never: one that reads like the other would tell it. */
    public static final String NICKNAME_IS_USERNAME = "아이디와 다른 닉네임을 써 주세요. 닉네임은 다른 사람에게 보입니다.";
    public static final String USERNAME_IS_NICKNAME = "닉네임과 다른 아이디를 써 주세요. 닉네임은 다른 사람에게 보입니다.";

    private final AccountService accountService;
    private final UserProfileRepository profileRepository;
    private final WordFilter wordFilter;
    private final BlockedEmailDomains blockedEmailDomains;
    private final NicknameLengthLimit nicknameLength;
    private final List<ReservedName> reservedNames;

    public MemberAccountRules(AccountService accountService, UserProfileRepository profileRepository, WordFilter wordFilter,
                              BlockedEmailDomains blockedEmailDomains, NicknameLengthLimit nicknameLength,
                              List<ReservedName> reservedNames) {
        this.reservedNames = reservedNames;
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
        if (email != null && !email.isBlank() && !email.equals(profile.getEmail())) {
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

    /** Refuses (400 on {@code nickname}) a nickname longer than the site's limit, with a comma or hidden character, with a banned word, or (409) the site's own ({@link ReservedName}). */
    public void requireAllowedNickname(String nickname) {
        NicknameLook.problem(nickname).ifPresent(problem -> {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", problem);
        });
        nicknameLength.requireFits(nickname);
        wordFilter.requireAllowedNickname(nickname);
        if (reserved(nickname)) {
            throw new BusinessException(HttpStatus.CONFLICT, "nickname", AccountService.NICKNAME_TAKEN);
        }
    }

    public boolean allowsNickname(String nickname) {
        return NicknameLook.problem(nickname).isEmpty() && nicknameLength.fits(nickname) && wordFilter.findInNickname(nickname).isEmpty()
                && !reserved(nickname);
    }

    /** Whether the nickname reads the same as a name the site itself uses. */
    private boolean reserved(String nickname) {
        return reservedNames.stream().anyMatch(reserved -> readsTheSame(nickname, reserved.name()));
    }

    /** Refuses (400 on {@code nickname}) a new nickname that reads the same as the account's username. */
    public void requireUnlikeUsername(String nickname, String username) {
        if (readsTheSame(nickname, username)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", NICKNAME_IS_USERNAME);
        }
    }

    /** Refuses (400 on {@code username}) a new username that reads the same as the member's nickname. */
    public void requireUnlikeNickname(String username, User user) {
        if (readsTheSame(profile(user).getNickname(), username)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "username", USERNAME_IS_NICKNAME);
        }
    }

    /**
     * What is wrong with an administrator's nickname, if anything: how it is written, its length, or the username used
     * as it. The banned words are left out, since they keep members from posing as an administrator.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public Optional<String> nicknameProblem(String nickname, String username) {
        var characters = NicknameLook.problem(nickname);
        if (characters.isPresent()) {
            return characters;
        }
        if (nickname.codePointCount(0, nickname.length()) < NicknameLengthLimit.MIN || !nicknameLength.fits(nickname)) {
            return Optional.of(nicknameLength.tooLong(nickname.length()));
        }
        if (reserved(nickname)) {
            return Optional.of(AccountService.NICKNAME_TAKEN);
        }
        return readsTheSame(nickname, username) ? Optional.of(NICKNAME_IS_USERNAME) : Optional.empty();
    }

    /** Whether the two look alike to a reader (case, width, spaces). */
    public static boolean readsTheSame(String nickname, String username) {
        return NicknameLook.key(nickname).equals(NicknameLook.key(username));
    }

    public AccountService.NewAccount create(String username, String rawPassword, String nickname, String email) {
        requireAllowedNickname(nickname);
        requireUnlikeUsername(nickname, username);
        return accountService.create(username, rawPassword, nickname, email);
    }

    /**
     * Saves the nickname, the email and, when given, a new password; returns the names of what changed (nickname,
     * email, password), empty when nothing did. Only a new nickname is checked against the length limit, the banned
     * words and the username, so a member whose old one no longer passes can still change other things.
     */
    public Set<String> change(User user, UserProfile profile, String nickname, String email, String newPassword) {
        var changed = new LinkedHashSet<String>();
        if (!nickname.equals(profile.getNickname())) {
            requireAllowedNickname(nickname);
            requireUnlikeUsername(nickname, user.getUsername());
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

    /** The profile of an account that has none yet (an administrator made on the server, now a member), by the same rules. */
    public UserProfile createProfile(User user, String nickname, String email) {
        requireAllowedNickname(nickname);
        requireUnlikeUsername(nickname, user.getUsername());
        return accountService.createProfile(user, nickname, email);
    }

    /** The member's profile (nickname, email); 404 when the account has none. */
    public UserProfile profile(User user) {
        return profileRepository.findById(user.getId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원 정보를 찾을 수 없습니다."));
    }
}
