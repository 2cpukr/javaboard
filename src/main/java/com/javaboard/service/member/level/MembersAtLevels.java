package com.javaboard.service.member.level;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Members (withdrawn ones included, since they may come back) at each level above the asked highest level. */
@Component
class MembersAtLevels implements MemberLevelUsage {

    private static final String MENU = "members";

    private final UserRepository users;
    private final AuditRecorder auditRecorder;

    MembersAtLevels(UserRepository users, AuditRecorder auditRecorder) {
        this.users = users;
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
    public void move(List<Use> uses, Map<String, Integer> levels) {
        for (var use : uses) {
            int to = levels.get(use.key());
            int changed = users.moveMembersAtLevel(use.level(), to, Instant.now());
            if (changed > 0) {
                auditRecorder.recordAdminAction(AuditAction.MEMBER_LEVEL_BULK_UPDATE, String.valueOf(use.level()),
                        "only=" + use.level() + ",to=" + to + ",count=" + changed);
            }
        }
    }
}
