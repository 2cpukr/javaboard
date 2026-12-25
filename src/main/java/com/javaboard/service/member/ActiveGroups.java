package com.javaboard.service.member;

import com.javaboard.dto.member.MemberGroupView;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.security.RequestMemo;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * The active groups of a member, read once per request: the page header shows them and the permission check counts
 * the member as them, so both share one query.
 */
@Service
public class ActiveGroups {

    private final UserGroupMemberRepository memberships;

    public ActiveGroups(UserGroupMemberRepository memberships) {
        this.memberships = memberships;
    }

    /** The member's active groups by id. */
    @Transactional(readOnly = true)
    public List<MemberGroupView> of(Long userId) {
        return RequestMemo.get(ActiveGroups.class.getName() + "." + userId,
                () -> memberships.findActiveGroups(userId).stream().map(MemberViews::group).toList());
    }

    /** The members of the active groups with these codes who may be given permissions (ACTIVE, level 2 or above), by id. */
    @Transactional(readOnly = true)
    public List<Long> members(Collection<String> codes, int most) {
        return codes.isEmpty() ? List.of() : memberships.findActiveMemberIds(codes, Limit.of(most));
    }
}
