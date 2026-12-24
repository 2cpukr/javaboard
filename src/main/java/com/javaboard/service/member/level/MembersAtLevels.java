package com.javaboard.service.member.level;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Members (withdrawn ones included, since they may come back) at each level above the asked highest level. */
@Component
class MembersAtLevels implements MemberLevelUsage {

    static final String MENU = "members";

    private final UserRepository users;
    private final MemberLevelHistory history;
    private final AuditRecorder auditRecorder;

    MembersAtLevels(UserRepository users, MemberLevelHistory history, AuditRecorder auditRecorder) {
        this.users = users;
        this.history = history;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public List<Use> above(int highest) {
        return users.countMembersByLevel().stream().filter(row -> ((Number) row[0]).intValue() > highest)
                .map(row -> use(((Number) row[0]).intValue(), ((Number) row[1]).longValue()))
                .sorted(java.util.Comparator.comparingInt(Use::level)).toList();
    }

    private Use use(int level, long count) {
        long withdrawn = users.countByMemberLevelAndStatus(level, MemberStatus.WITHDRAWN);
        return new Use("member:" + level, MENU, "레벨 " + level + " 회원 " + count + "명",
                withdrawn == 0 ? null : "탈퇴 회원 " + withdrawn + "명 포함", level, count);
    }

    @Override
    public List<Moved> move(List<Use> uses, Map<String, Integer> levels) {
        for (var use : uses) {
            int to = levels.get(use.key());
            int changed = history.moveMembers(use.level(), use.level(), to);
            if (changed > 0) {
                auditRecorder.recordAdminAction(AuditAction.MEMBER_LEVEL_BULK_UPDATE, String.valueOf(use.level()),
                        "only=" + use.level() + ",to=" + to + ",count=" + changed);
            }
        }
        return List.of(); // the history keeps each member's level
    }

    @Override
    public List<Moved> undoable(List<Moved> moved) {
        return List.of();
    }

    @Override
    public void undo(List<Moved> moved) {
        // MemberLevelHistory moves members back
    }
}
