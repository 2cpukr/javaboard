package com.javaboard.service.member;

import com.javaboard.dto.common.NicknameLook;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.SessionAccountGuard;
import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import com.javaboard.service.member.verification.AccountChangeNotices;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;

/**
 * Creating sign-in accounts ({@code users} with their {@code user_profiles} row) and the uniqueness rules they share,
 * for members and administrators alike. Usernames are never reused, including those of withdrawn accounts; emails
 * and nicknames are unique across all profiles. Runs inside the caller's transaction.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AccountService {

    public static final String USERNAME_TAKEN = "이미 사용 중인 아이디입니다.";
    public static final String EMAIL_TAKEN = "이미 사용 중인 이메일입니다.";
    public static final String NICKNAME_TAKEN = "이미 사용 중인 닉네임입니다.";
    /** A member's own sign-up never says whether the username or the email is the one taken. */
    public static final String SIGNUP_TAKEN = "이미 등록된 회원 정보(아이디 또는 이메일)가 포함되어 있거나, 입력 정보가 유효하지 않습니다.";
    public static final String USERNAME_FIXED = "아이디는 SNS로 가입할 때 정해진 것을 한 번만 바꿀 수 있습니다.";

    private static final String USERNAME_CHARACTERS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int GENERATED_SUFFIX_LENGTH = 8;
    private static final int GENERATE_ATTEMPTS = 20;

    /** A new account and its profile. */
    public record NewAccount(User user, UserProfile profile) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityManager entityManager;
    private final SessionAccountGuard sessionAccountGuard;
    private final AccountChangeNotices notices;

    public AccountService(UserRepository userRepository, UserProfileRepository profileRepository,
                          PasswordEncoder passwordEncoder, EntityManager entityManager,
                          SessionAccountGuard sessionAccountGuard, AccountChangeNotices notices) {
        this.notices = notices;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
        this.entityManager = entityManager;
        this.sessionAccountGuard = sessionAccountGuard;
    }

    /** Creates the account after checking that the username, email and nickname are free (409 otherwise). */
    public NewAccount create(String username, String rawPassword, String nickname, String email) {
        if (userRepository.findByUsername(username).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "username", USERNAME_TAKEN);
        }
        requireEmailFree(email);
        requireNicknameFree(nickname);
        var encoded = passwordEncoder.encode(rawPassword);
        try {
            var user = userRepository.save(new User(username, encoded));
            var profile = addProfile(user, nickname, email);
            // Writes the profile now, so a sign-up that loses a race for the same username, email or nickname gets the
            // form's refusal instead of a constraint error at commit.
            entityManager.flush();
            return new NewAccount(user, profile);
        } catch (DataIntegrityViolationException | ConstraintViolationException takenMeanwhile) {
            throw new BusinessException(HttpStatus.CONFLICT, SIGNUP_TAKEN);
        }
    }

    /**
     * A member's own sign-up: refuses (409, above the form) when the username or the email is taken, without saying
     * which, so the page cannot be used to learn whether an account exists. Both are always looked up and the password
     * is hashed before refusing, so a refusal takes about as long as a sign-up.
     */
    public void requireNewSignup(String username, String email, String rawPassword) {
        boolean usernameTaken = userRepository.existsByUsername(username);
        boolean emailTaken = profileRepository.existsByEmail(email);
        if (usernameTaken || emailTaken) {
            passwordEncoder.encode(rawPassword);
            throw new BusinessException(HttpStatus.CONFLICT, SIGNUP_TAKEN);
        }
    }

    /**
     * Creates an account without a password for an SNS sign-up, with a generated username ({@code <prefix>_} and 8
     * random letters or digits, e.g. {@code naver_k3j9x2ab}) the member may change once; email and nickname must be free.
     */
    public NewAccount createWithGeneratedUsername(String prefix, String nickname, String email) {
        requireEmailFree(email);
        requireNicknameFree(nickname);
        var user = userRepository.save(User.withGeneratedUsername(generateUsername(prefix)));
        return new NewAccount(user, addProfile(user, nickname, email));
    }

    /** Replaces a generated username (once); 409 when it is taken, 400 when the username is no longer generated. */
    public void changeGeneratedUsername(User user, String username) {
        if (!Boolean.TRUE.equals(user.getUsernameGenerated())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "username", USERNAME_FIXED);
        }
        if (!username.equals(user.getUsername()) && userRepository.existsByUsername(username)) {
            throw new BusinessException(HttpStatus.CONFLICT, "username", USERNAME_TAKEN);
        }
        user.changeGeneratedUsername(username);
    }

    private String generateUsername(String prefix) {
        for (int attempt = 0; attempt < GENERATE_ATTEMPTS; attempt++) {
            var candidate = new StringBuilder(prefix).append('_');
            for (int i = 0; i < GENERATED_SUFFIX_LENGTH; i++) {
                candidate.append(USERNAME_CHARACTERS.charAt(RANDOM.nextInt(USERNAME_CHARACTERS.length())));
            }
            if (!userRepository.existsByUsername(candidate.toString())) {
                return candidate.toString();
            }
        }
        throw new IllegalStateException("Could not generate a free username");
    }

    /** Gives an account without a profile (e.g. the seeded admin) one; the nickname must be free. */
    public UserProfile createProfile(User user, String nickname, String email) {
        requireNicknameFree(nickname);
        if (email == null || email.isBlank()) {
            return addProfile(user, nickname, null);
        }
        requireEmailFree(email);
        return addProfile(user, nickname, email);
    }

    public void requireEmailFree(String email) {
        if (profileRepository.existsByEmail(email)) {
            throw new BusinessException(HttpStatus.CONFLICT, "email", EMAIL_TAKEN);
        }
    }

    /**
     * Sets a new email when it differs (it must be free), which makes it unverified again; true when it changed. The
     * address it had, when verified, is told by mail ({@link AccountChangeNotices}). When
     * the member last verified an email ({@code email_verified_at}) is kept: it tells a member who once verified from a
     * sign-up never finished ({@link UnverifiedMemberCleanup}). An account without an email (an administrator made on the
     * server) stays without one when none is given; one that has an email cannot lose it.
     */
    public boolean changeEmail(UserProfile profile, String email) {
        if (email == null || email.isBlank()) {
            if (profile.getEmail() == null) {
                return false;
            }
            throw new BusinessException(HttpStatus.BAD_REQUEST, "email", "이메일을 입력하세요.");
        }
        if (email.equals(profile.getEmail())) {
            return false;
        }
        requireEmailFree(email);
        notices.emailChanging(profile);
        profile.setEmail(email);
        profile.setEmailVerified(false);
        return true;
    }

    /** Sets a new nickname when it differs (it must be free) and remembers when; true when it changed. */
    public boolean changeNickname(UserProfile profile, String nickname) {
        if (nickname.equals(profile.getNickname())) {
            return false;
        }
        // The member's own nickname written another way (its case, spacing) is theirs to take.
        if (!NicknameLook.key(nickname).equals(profile.getNicknameKey())) {
            requireNicknameFree(nickname);
        }
        profile.setNickname(nickname);
        profile.setNicknameChangedAt(Instant.now());
        return true;
    }

    /**
     * Stores a new password (an account made through SNS sign-up may get its first one). Other sessions of the account end on their next request; the current session stays
     * signed in when it belongs to this account (someone changing their own password). The account's verified email is
     * told by mail ({@link AccountChangeNotices}).
     */
    public void changePassword(User user, String rawPassword) {
        var hash = passwordEncoder.encode(rawPassword);
        user.setPasswordHash(hash);
        sessionAccountGuard.refreshCurrentSession(user.getId(), hash);
        profileRepository.findById(user.getId()).ifPresent(notices::passwordChanged);
    }

    /**
     * Whether the raw password is the account's current one (re-confirming before a sensitive change). Reads nothing
     * from the database, so it also runs outside a transaction (the SNS link check keeps its failure count apart).
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public boolean passwordMatches(User user, String rawPassword) {
        return rawPassword != null && user.hasPassword() && passwordEncoder.matches(rawPassword, user.getPasswordHash());
    }

    /** Whether nobody has the nickname, nor one that only reads the same (case, width, spaces, hidden characters). */
    @Transactional(propagation = Propagation.SUPPORTS)
    public boolean nicknameFree(String nickname) {
        return !profileRepository.existsByNickname(nickname) && !profileRepository.existsByNicknameKey(NicknameLook.key(nickname));
    }

    private void requireNicknameFree(String nickname) {
        if (!nicknameFree(nickname)) {
            throw new BusinessException(HttpStatus.CONFLICT, "nickname", NICKNAME_TAKEN);
        }
    }

    private UserProfile addProfile(User user, String nickname, String email) {
        var profile = new UserProfile(user, nickname);
        profile.setEmail(email);
        // The profile shares the user's id, so persist it explicitly instead of merging.
        entityManager.persist(profile);
        return profile;
    }
}
