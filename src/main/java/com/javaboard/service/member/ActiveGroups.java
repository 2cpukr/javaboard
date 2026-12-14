package com.javaboard.service.member;

import com.javaboard.dto.member.MemberGroupView;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.security.RequestMemo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
}
