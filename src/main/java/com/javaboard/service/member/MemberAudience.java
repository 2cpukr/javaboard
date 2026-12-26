package com.javaboard.service.member;

import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Who a site mailing is for, reading ids only: every ACTIVE member (a notice), and a list of members narrowed to a level
 * and up or to a group.
 */
@Service
public class MemberAudience {

    private final UserRepository users;
    private final UserGroupMemberRepository memberships;

    public MemberAudience(UserRepository users, UserGroupMemberRepository memberships) {
        this.users = users;
        this.memberships = memberships;
    }

    /** Ids of ACTIVE members (super administrators are not members) after {@code afterId}, at most {@code size}, by id. */
    @Transactional(readOnly = true)
    public List<Long> activeMemberIds(long afterId, int size) {
        return users.findActiveMemberIdsAfter(afterId,
                PageRequest.of(0, Math.clamp(size, 1, 1000)));
    }

    /** How many {@link #activeMemberIds} finds, narrowed to {@code level} and up or to a group (null: not narrowed). */
    @Transactional(readOnly = true)
    public long count(Integer level, Long groupId) {
        return users.countActiveMembers(level == null ? 0 : level, groupId == null ? 0 : groupId);
    }

    /** Of {@code ids}, those at {@code level} or above. */
    @Transactional(readOnly = true)
    public Set<Long> atLevel(Collection<Long> ids, int level) {
        return ids.isEmpty() ? Set.of() : new HashSet<>(users.findIdsAtLevel(ids, level));
    }

    /** Of {@code ids}, those in the active group {@code groupId}. */
    @Transactional(readOnly = true)
    public Set<Long> inGroup(Collection<Long> ids, Long groupId) {
        return ids.isEmpty() ? Set.of() : new HashSet<>(memberships.findIdsInGroup(ids, groupId));
    }
}
