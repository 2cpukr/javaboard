package com.javaboard.service.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.domain.security.AdminUser;

import com.javaboard.domain.member.MemberStatus;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.AdminAccounts;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Optional;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Finds members ({@code users} rows without an {@code admin_users} row): for the member admin screens, and the
 * accounts members can reach by nickname (messages; administrators too, not the top administrator).
 */
@Component
public class MemberLookup {

    /** Said on the admin forms when {@link #byNickname} finds nobody. */
    public static final String NOBODY = "회원을 찾을 수 없습니다.";

    private final UserRepository userRepository;
    private final AdminAccounts adminAccounts;
    private final UserProfileRepository profileRepository;
    private final EntityManager entityManager;

    public MemberLookup(UserRepository userRepository, AdminAccounts adminAccounts,
                        UserProfileRepository profileRepository, EntityManager entityManager) {
        this.entityManager = entityManager;
        this.userRepository = userRepository;
        this.adminAccounts = adminAccounts;
        this.profileRepository = profileRepository;
    }

    /**
     * The ACTIVE accounts with these exact nicknames, by nickname, in one query: members, and administrators with a
     * profile nickname (they send and receive messages too) except the top administrator. Nicknames that are
     * unknown, withdrawn, blocked or the top administrator's are missing from the answer.
     */
    /**
     * Whether the member is still one (not withdrawn or purged; a blocked member still is), share-locking their row until the caller's transaction
     * ends, so a withdrawal or purge at the same moment cannot leave behind what the caller writes for them.
     */
    @Transactional
    public boolean lockMember(Long memberId) {
        return memberId != null && userRepository.lockIdWithoutStatus(memberId, MemberStatus.WITHDRAWN).isPresent();
    }

    /**
     * Holds the account's row until the caller's transaction ends, so that what counts its earlier actions and then
     * writes one more is done one request at a time.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void hold(Long userId) {
        userRepository.lockRow(userId);
    }

    @Transactional(readOnly = true)
    public Map<String, User> activeByNickname(Collection<String> nicknames) {
        if (nicknames.isEmpty()) {
            return Map.of();
        }
        return profileRepository.findActiveByNickname(nicknames).stream()
                .collect(Collectors.toMap(profile -> profile.getNickname(), profile -> profile.getUser()));
    }

    /** The ACTIVE member or administrator with this username; empty for the top administrator ({@code AdminUser.memberSide}). */
    @Transactional(readOnly = true)
    public Optional<User> activeByUsername(String username) {
        return userRepository.findByUsername(AccountRules.normalizeUsername(username))
                .filter(user -> user.getStatus() == MemberStatus.ACTIVE)
                .filter(user -> adminAccounts.of(user.getId()).map(AdminUser::memberSide).orElse(true));
    }

    /**
     * The account with this whole nickname, in any status: how administrators name a member on a form. A username is
     * not taken (members see nicknames, and one member's nickname may read as another's username).
     */
    @Transactional(readOnly = true)
    public Optional<User> byNickname(String nickname) {
        return profileRepository.findByNickname(AccountRules.normalizeNickname(nickname)).map(UserProfile::getUser);
    }

    /** The username of an account by id (username only), for admin links that carry the id rather than the username. */
    @Transactional(readOnly = true)
    public Optional<String> usernameOf(Long userId) {
        return userRepository.findUsernameById(userId);
    }

    /**
     * The member with this id, in any status, for the member admin screens; 404 when there is none or the account is an
     * administrator (managed on the administrator screen, {@code AdminUser.managedAsMember}).
     */
    public User require(Long memberId) {
        return userRepository.findById(memberId)
                .filter(candidate -> adminAccounts.of(candidate.getId())
                        .map(AdminUser::managedAsMember).orElse(true))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
    }

    /** A member an administrator may change: 404 for none or an administrator, 409 once withdrawn. */
    public User requireChangeable(Long memberId) {
        var user = require(memberId);
        if (user.getStatus() == MemberStatus.WITHDRAWN) {
            throw new BusinessException(HttpStatus.CONFLICT, "탈퇴한 회원은 변경할 수 없습니다.");
        }
        return user;
    }

    /**
     * {@link #requireChangeable}, with the member's row re-read and locked until the transaction ends: an edit that
     * merges what two administrators changed ({@link MemberEditMerge}) must not interleave with another one.
     */
    public User lockChangeable(Long memberId) {
        var user = require(memberId);
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        if (user.getStatus() == MemberStatus.WITHDRAWN) {
            throw new BusinessException(HttpStatus.CONFLICT, "탈퇴한 회원은 변경할 수 없습니다.");
        }
        return user;
    }

    /**
     * The signed-in member acting on their own account: members and administrators that are also members
     * ({@code AdminUser.memberSide}); administrators only (404) and accounts no longer active (403) are refused.
     */
    public User requireActive(Long memberId) {
        var user = userRepository.findById(memberId)
                .filter(candidate -> adminAccounts.of(candidate.getId())
                        .map(AdminUser::memberSide).orElse(true))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
        if (user.getStatus() != MemberStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "사용할 수 없는 계정입니다.");
        }
        return user;
    }
}
