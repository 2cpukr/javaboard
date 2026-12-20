package com.javaboard.service.member.level;

import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Refuses member actions to level-1 members, who are treated like visitors (messages, votes, poll votes, reports...).
 * Board actions are refused by the board permissions, where level-1 members count as visitors.
 */
@Component
public class MemberLevelGuard {

    public static final String RESTRICTED = "이용이 제한된 회원입니다.";

    private final UserRepository users;

    public MemberLevelGuard(UserRepository users) {
        this.users = users;
    }

    /** 403 for a member at level 1 (call inside the action's transaction). */
    public void requireMember(Long memberId) {
        if (restricted(memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, RESTRICTED);
        }
    }

    /** Whether the member is at level 1 (or unknown), treated like a visitor. */
    public boolean restricted(Long memberId) {
        var level = memberId == null ? MemberLevels.VISITOR
                : users.findById(memberId).map(user -> user.getMemberLevel()).orElse(MemberLevels.VISITOR);
        return level <= MemberLevels.VISITOR;
    }
}
