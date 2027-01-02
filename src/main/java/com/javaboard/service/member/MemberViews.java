package com.javaboard.service.member;

import com.javaboard.domain.member.MemberSuspension;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.dto.member.MemberGroupView;
import com.javaboard.dto.member.MemberView;
import com.javaboard.dto.member.WithdrawnMemberView;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.PeriodText;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the member views shown on the admin screens, loading profiles and group memberships for a whole page at
 * once. Nickname, username, email, last sign-in (time and IP) and join time are masked ({@link MemberMask}): an
 * administrator sees them whole only by asking for one member ({@link MemberInfoViewService}, audited). Call inside a transaction.
 */
@Component
public class MemberViews {

    private final UserProfileRepository profileRepository;
    private final UserGroupMemberRepository membershipRepository;
    private final DisplayTime displayTime;
    private final MemberSuspensions suspensions;
    private final MemberSignInLocks signInLocks;
    /** Asked for when needed, because it needs services that need these views. */
    private final ObjectProvider<MemberAutoPurge> autoPurge;

    public MemberViews(UserProfileRepository profileRepository, UserGroupMemberRepository membershipRepository,
                       DisplayTime displayTime, MemberSuspensions suspensions, MemberSignInLocks signInLocks,
                       ObjectProvider<MemberAutoPurge> autoPurge) {
        this.suspensions = suspensions;
        this.signInLocks = signInLocks;
        this.profileRepository = profileRepository;
        this.membershipRepository = membershipRepository;
        this.displayTime = displayTime;
        this.autoPurge = autoPurge;
    }

    public Page<MemberView> members(Page<User> users) {
        var ids = ids(users);
        var profiles = profiles(ids);
        var groups = groupsByUser(ids);
        var blocks = suspensions.of(users.getContent());
        var locks = signInLocks.of(users.getContent());
        return users.map(user -> member(user, profiles.get(user.getId()), groups.getOrDefault(user.getId(), List.of()),
                blocks.get(user.getId()), locks.get(user.getId())));
    }

    public Page<WithdrawnMemberView> withdrawn(Page<User> users) {
        var profiles = profiles(ids(users));
        var wait = autoPurge.getObject().period();
        return users.map(user -> {
            var profile = profiles.get(user.getId());
            return new WithdrawnMemberView(user.getId(), MemberMask.username(user.getUsername()),
                    profile != null ? MemberMask.nickname(profile.getNickname()) : null,
                    profile != null ? MemberMask.email(profile.getEmail()) : null,
                    MemberMask.time(displayTime.format(user.getCreatedAt())), displayTime.format(user.getWithdrawnAt()),
                    MemberMask.time(displayTime.format(user.getLastLoginAt())), MemberMask.ip(user.getLastLoginIp()),
                    wait.isZero() || user.getWithdrawnAt() == null ? null
                            : displayTime.formatDate(PeriodText.after(user.getWithdrawnAt(), wait)));
        });
    }

    /** The member with their profile and groups loaded. */
    public MemberView member(User user) {
        return member(user, groupsByUser(List.of(user.getId())).getOrDefault(user.getId(), List.of()));
    }

    /** The member with their profile loaded and the given groups. */
    public MemberView member(User user, List<UserGroup> groups) {
        return member(user, profileRepository.findById(user.getId()).orElse(null), groups);
    }

    public MemberView member(User user, UserProfile profile, List<UserGroup> groups) {
        return member(user, profile, groups, suspensions.of(List.of(user)).get(user.getId()),
                signInLocks.of(List.of(user)).get(user.getId()));
    }

    private MemberView member(User user, UserProfile profile, List<UserGroup> groups, MemberSuspension block,
                              Instant lockedUntil) {
        return new MemberView(user.getId(), MemberMask.username(user.getUsername()),
                profile != null ? MemberMask.nickname(profile.getNickname()) : null,
                profile != null ? MemberMask.email(profile.getEmail()) : null,
                groups.stream().map(MemberViews::group).toList(),
                user.getStatus().name(), user.getMemberLevel(),
                MemberMask.time(displayTime.format(user.getCreatedAt())), MemberMask.time(displayTime.format(user.getLastLoginAt())),
                MemberMask.ip(user.getLastLoginIp()), block == null ? null : block.getReason(),
                block == null ? null : displayTime.lastDay(block.getExpiresAt()),
                user.isLevelWaitingForEmail(), profile != null && profile.isIconBanned(), displayTime.format(lockedUntil),
                profile == null || profile.getEmailBounce() == null ? null : profile.getEmailBounce().label(),
                profile == null ? null : displayTime.format(profile.getEmailBouncedAt()));
    }

    public static MemberGroupView group(UserGroup group) {
        return new MemberGroupView(group.getId(), group.getCode(), group.getName(), Boolean.TRUE.equals(group.getIsActive()));
    }

    private Map<Long, UserProfile> profiles(Collection<Long> userIds) {
        Map<Long, UserProfile> profiles = new HashMap<>();
        profileRepository.findAllById(userIds).forEach(profile -> profiles.put(profile.getUserId(), profile));
        return profiles;
    }

    private Map<Long, List<UserGroup>> groupsByUser(Collection<Long> userIds) {
        Map<Long, List<UserGroup>> groups = new HashMap<>();
        if (userIds.isEmpty()) {
            return groups;
        }
        for (var membership : membershipRepository.findAllByUser_IdInOrderByGroup_IdAsc(userIds)) {
            groups.computeIfAbsent(membership.getId().getUserId(), id -> new ArrayList<>()).add(membership.getGroup());
        }
        return groups;
    }

    private static List<Long> ids(Page<User> users) {
        return users.getContent().stream().map(User::getId).toList();
    }
}
