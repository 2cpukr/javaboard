package com.javaboard.service.member;

import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Narrows a list of members to a level and up or to a group (who a site mailing is for), reading ids only. */
@Service
public class MemberAudience {

    private final UserRepository users;
    private final UserGroupMemberRepository memberships;

    public MemberAudience(UserRepository users, UserGroupMemberRepository memberships) {
        this.users = users;
        this.memberships = memberships;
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
