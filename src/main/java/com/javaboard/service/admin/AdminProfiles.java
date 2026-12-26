package com.javaboard.service.admin;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.dto.common.AccountRules;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.MemberAccountRules;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * An administrator's nickname and email, super administrators included. The nickname is what everyone sees on their
 * posts, so it follows the members' rules and is never the username, not even one kept from before; only the nickname
 * banned words are not asked, since they keep members from posing as an administrator. An account without a nickname
 * is shown as "관리자" ({@code MemberDisplayNames}). Runs inside the caller's transaction.
 */
@Component
public class AdminProfiles {

    private final UserProfileRepository profileRepository;
    private final AccountService accountService;
    private final MemberAccountRules rules;

    public AdminProfiles(UserProfileRepository profileRepository, AccountService accountService, MemberAccountRules rules) {
        this.profileRepository = profileRepository;
        this.accountService = accountService;
        this.rules = rules;
    }

    Optional<UserProfile> of(User user) {
        return profileRepository.findById(user.getId());
    }

    Map<Long, UserProfile> byUserId(Collection<Long> userIds) {
        var profiles = new HashMap<Long, UserProfile>();
        profileRepository.findAllById(userIds).forEach(profile -> profiles.put(profile.getUserId(), profile));
        return profiles;
    }

    /** Whether the administrator still has to choose a nickname: none yet, or one that reads the same as the username. */
    static boolean needsNickname(User user, UserProfile profile) {
        return profile == null || profile.getNickname() == null
                || MemberAccountRules.readsTheSame(profile.getNickname(), user.getUsername());
    }

    /** A new administrator's account with its nickname and email. */
    AccountService.NewAccount create(String username, String rawPassword, String nickname, String email) {
        requireAllowed(nickname, username);
        return accountService.create(username, rawPassword, nickname, email);
    }

    /** Saves the nickname (looked at only when it is a new one, or still the username) and the email; an account made without a profile gets one. */
    UserProfile save(User user, String nickname, String email) {
        var profile = of(user).orElse(null);
        if (needsNickname(user, profile) || !nickname.equals(profile.getNickname())) {
            requireAllowed(nickname, user.getUsername());
        }
        if (profile == null) {
            return accountService.createProfile(user, nickname, email);
        }
        accountService.changeNickname(profile, nickname);
        accountService.changeEmail(profile, email);
        return profile;
    }

    /** What is wrong with a nickname typed outside a form ({@code --create-admin}), if anything. */
    Optional<String> problem(String nickname, String username) {
        if (nickname == null || nickname.isBlank()) {
            return Optional.of("닉네임을 입력하세요.");
        }
        return rules.nicknameProblem(nickname, username)
                .or(() -> accountService.nicknameFree(nickname) ? Optional.empty() : Optional.of(AccountService.NICKNAME_TAKEN));
    }

    private void requireAllowed(String nickname, String username) {
        rules.nicknameProblem(AccountRules.normalizeNickname(nickname), username).ifPresent(problem -> {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", problem);
        });
    }
}
