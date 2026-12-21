package com.javaboard.service.message;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.message.MessageBlockRepository;
import com.javaboard.service.admin.AdministratorKeys;
import com.javaboard.service.auditlog.MemberAuditLogReader;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.point.PointSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;

/**
 * Whether a member may block someone now, by {@link BlockRules}, and whom: never themselves or an administrator
 * ({@link AdministratorKeys}). Pages ask {@link #allows} for every name's member menu, so the answer is kept per member
 * for a minute ({@code javaboard.block.cache-ttl}) and forgotten when their blocks change; {@link #require} checks again for real when a block is saved.
 * A refused member is told only that they cannot block now; the block page shows the rules.
 */
@Component
public class BlockLimits {

    public static final String REFUSED = "지금은 회원을 차단할 수 없습니다. 차단 조건을 확인하세요.";
    public static final String ADMINISTRATOR = "관리자는 차단할 수 없습니다.";

    private final BlockRules rules;
    private final MessageBlockRepository blocks;
    private final MemberRecords users;
    private final PointSettings pointSettings;
    private final MemberAuditLogReader memberLogs;
    private final AdministratorKeys administrators;
    private final MemberWriteGate gate;
    private final RecentCache<Long, Boolean> answers;

    public BlockLimits(BlockRules rules, MessageBlockRepository blocks, MemberRecords users, PointSettings pointSettings,
                       MemberAuditLogReader memberLogs, AdministratorKeys administrators, MemberWriteGate gate,
                       @Value("${javaboard.block.cache-ttl:1m}") Duration cacheTtl) {
        this.answers = new RecentCache<>(10_000, cacheTtl);
        this.rules = rules;
        this.blocks = blocks;
        this.users = users;
        this.pointSettings = pointSettings;
        this.memberLogs = memberLogs;
        this.administrators = administrators;
        this.gate = gate;
    }

    /** Whether {@code memberId} may block someone now (kept for a while; {@code false} for a visitor). */
    @Transactional(readOnly = true)
    public boolean allows(Long memberId) {
        if (memberId == null) {
            return false;
        }
        var known = answers.get(memberId);
        if (known.isPresent()) {
            return known.get();
        }
        boolean allowed = check(memberId);
        answers.put(memberId, allowed);
        return allowed;
    }

    /** Whether {@code memberId} may block the member with this public id now: {@link #allows}, not an administrator. */
    @Transactional(readOnly = true)
    public boolean allows(Long memberId, String targetKey) {
        return targetKey != null && !administrators.isAdministrator(targetKey) && allows(memberId);
    }

    /** Whether {@code memberId} may block the member with this id now: {@link #allows}, not an administrator. */
    @Transactional(readOnly = true)
    public boolean allows(Long memberId, Long targetId) {
        return targetId != null && !administrators.isAdministrator(targetId) && allows(memberId);
    }

    /** The public ids of the members nobody may block (administrators), for pages. */
    public java.util.Set<String> unblockable() {
        return administrators.keys();
    }

    /**
     * 403 unless {@code memberId} may block {@code target} now, checked for real; in the transaction that saves the
     * block, with the member's {@link MemberWriteGate} held, so blocks sent at the same moment count one another.
     */
    public void require(Long memberId, User target) {
        if (administrators.isAdministrator(target.getId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", ADMINISTRATOR);
        }
        gate.hold(memberId);
        if (!check(memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, REFUSED);
        }
    }

    private boolean check(Long memberId) {
        var member = users.find(memberId).orElse(null);
        if (member == null) {
            return false;
        }
        var now = Instant.now();
        if (rules.memberDays() > 0 && member.getCreatedAt().isAfter(daysBefore(now, rules.memberDays()))) {
            return false;
        }
        if (member.getMemberLevel() < Math.max(rules.minLevel(), MemberLevels.NEW_MEMBER)) {
            return false;
        }
        if (rules.minPoints() > 0 && pointSettings.enabled() && member.getPoints() < rules.minPoints()) {
            return false;
        }
        if (rules.maxBlocks() > 0 && blocks.countByBlocker(memberId) >= rules.maxBlocks()) {
            return false;
        }
        return rules.periodLimit() == 0 || memberLogs.countSince(memberId, AuditAction.MESSAGE_BLOCK,
                daysBefore(now, rules.periodDays())) < rules.periodLimit();
    }

    /** The rules as they stand, one short line each, for the block page (rules turned off are left out). */
    @Transactional(readOnly = true)
    public java.util.List<String> ruleLines() {
        var lines = new java.util.ArrayList<String>();
        if (rules.memberDays() > 0) {
            lines.add("가입한 지 " + rules.memberDays() + "일이 지난 회원");
        }
        lines.add("레벨 " + Math.max(rules.minLevel(), MemberLevels.NEW_MEMBER) + " 이상");
        if (rules.minPoints() > 0 && pointSettings.enabled()) {
            lines.add("포인트 " + String.format("%,d", rules.minPoints()) + "점 이상");
        }
        if (rules.periodLimit() > 0) {
            lines.add(rules.periodDays() + "일에 " + rules.periodLimit() + "번까지");
        }
        if (rules.maxBlocks() > 0) {
            lines.add("한 번에 " + rules.maxBlocks() + "명까지");
        }
        lines.add("관리자는 차단할 수 없음");
        return java.util.List.copyOf(lines);
    }

    private static Instant daysBefore(Instant now, int days) {
        return now.minus(Duration.ofDays(days));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void forget(MemberBlocksChangedEvent event) {
        answers.removeIf(event.blockerId()::equals);
    }
}
