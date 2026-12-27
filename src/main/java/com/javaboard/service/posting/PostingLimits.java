package com.javaboard.service.posting;

import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.service.settings.DurationText;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.security.AdminAccounts;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.posting.PostingSettings.Audience;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Refuses writing past the limits of {@link PostingSettings} and {@link NewMemberSettings} with 429 and how long to
 * wait. Called before a post, reply, comment or message is saved. Counts the board audit log (posts and comments written, deleted ones too), so
 * deleting, signing in again or another server do not reset it. Members: the wait after signing up, the member rules,
 * and while new the new-member rules too; visitors: the rules per IP and for all visitors. Board managers and
 * administrator accounts are not limited.
 */
@Service
public class PostingLimits {

    private static final BiFunction<RateRule, String, String> UP_TO =
            (rule, wait) -> rule.sentence() + "까지 쓸 수 있습니다. " + wait + " 뒤에 다시 쓸 수 있습니다.";

    private final PostingSettings settings;
    private final NewMemberSettings newMembers;
    private final BoardAuditLogRepository logs;
    private final MemberRecords users;
    private final AdminAccounts admins;
    private final MemberLevelGuard levels;
    private final MemberWriteGate gate;

    public PostingLimits(PostingSettings settings, NewMemberSettings newMembers, BoardAuditLogRepository logs,
                         MemberRecords users, AdminAccounts admins, MemberLevelGuard levels, MemberWriteGate gate) {
        this.gate = gate;
        this.levels = levels;
        this.settings = settings;
        this.newMembers = newMembers;
        this.logs = logs;
        this.users = users;
        this.admins = admins;
    }

    /**
     * @param memberId the writer, or {@code null} for a visitor (counted by the request's IP)
     * @param manager  whether the writer manages the board (not limited)
     */
    @Transactional
    public void check(PostingKind kind, Long memberId, boolean manager) {
        if (manager) {
            return;
        }
        if (memberId == null) {
            var ip = AuditRecorder.currentOrigin().ipAddress();
            if (ip != null) {
                apply(settings.rules(kind, Audience.VISITOR_IP),
                        (since, page) -> logs.findTimesByVisitorIp(ip, kind.actions(), since, page),
                        UP_TO);
            }
            apply(settings.rules(kind, Audience.VISITORS),
                    (since, page) -> logs.findTimesByVisitors(kind.actions(), since, page),
                    (rule, wait) -> "지금은 비회원 " + kind.subject() + " 많아 잠시 쓸 수 없습니다. " + wait
                            + " 뒤에 다시 시도해 주세요.");
            return;
        }
        if (admins.of(memberId).isPresent()) {
            return;
        }
        // The member's requests at the same moment are counted one after another (call it in the saving transaction).
        gate.hold(memberId);
        var joined = joinedAt(memberId);
        requireWaited(kind, joined);
        BiFunction<Instant, PageRequest, List<Instant>> times =
                (since, page) -> logs.findTimesByUser(memberId, kind.actions(), since, page);
        apply(settings.rules(kind, Audience.MEMBER), times,
                UP_TO);
        if (isNew(joined)) {
            apply(newMembers.rules(kind), times,
                    (rule, wait) -> "가입 후 " + newMembers.days() + "일 동안은 " + rule.sentence()
                            + "까지 쓸 수 있습니다. " + wait + " 뒤에 다시 쓸 수 있습니다.");
        }
    }

    /**
     * Refuses a level-1 member, or one who signed up too recently, to send messages (messages need level 2). Holds the
     * member's {@link MemberWriteGate} first, so the daily limit counted next in the sending transaction sees the
     * messages of the member's other requests at the same moment.
     */
    @Transactional
    public void requireMessageWaited(Long memberId) {
        gate.hold(memberId);
        if (admins.of(memberId).isEmpty()) {
            levels.requireMember(memberId);
            requireWaited(PostingKind.MESSAGE, joinedAt(memberId));
        }
    }

    /** {@link #messageLimit}'s answer for an active administrator account: no daily message limit. */
    public static final int NO_MESSAGE_LIMIT = Integer.MAX_VALUE;

    /**
     * How many messages the member may send in 24 hours: {@code limit}, or less while new; an active administrator
     * account (registered or appointed; the top administrator sends none) has no limit ({@link #NO_MESSAGE_LIMIT}).
     */
    @Transactional(readOnly = true)
    public int messageLimit(Long memberId, int limit) {
        if (admins.of(memberId).filter(admin -> Boolean.TRUE.equals(admin.getIsActive())).isPresent()) {
            return NO_MESSAGE_LIMIT;
        }
        if (!isNew(joinedAt(memberId))) {
            return limit;
        }
        return Math.min(limit, newMembers.messagesPerDay());
    }

    private Instant joinedAt(Long memberId) {
        return users.joinedAt(memberId).orElse(Instant.EPOCH);
    }

    private boolean isNew(Instant joined) {
        int days = newMembers.days();
        return days > 0 && Instant.now().isBefore(joined.plus(Duration.ofDays(days)));
    }

    private void requireWaited(PostingKind kind, Instant joined) {
        var allowed = joined.plus(newMembers.waitAfterSignUp(kind));
        var now = Instant.now();
        if (now.isBefore(allowed)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "가입 후 "
                    + DurationText.subject(newMembers.waitAfterSignUp(kind)) + " 지나야 " + kind.object() + " 쓸 수 있습니다. "
                    + DurationText.waitOf(Duration.between(now, allowed)) + " 뒤에 쓸 수 있습니다.");
        }
    }

    /**
     * Refuses when a rule is full: the newest {@code max} times within its window. One query reads the newest times
     * within the longest window, as many as the largest rule allows.
     */
    private static void apply(List<RateRule> rules, BiFunction<Instant, PageRequest, List<Instant>> times,
                              BiFunction<RateRule, String, String> refusal) {
        if (rules.isEmpty()) {
            return;
        }
        var now = Instant.now();
        var longest = rules.stream().map(RateRule::window).max(Duration::compareTo).orElseThrow();
        int most = rules.stream().mapToInt(RateRule::max).max().orElseThrow();
        var recent = times.apply(now.minus(longest), PageRequest.of(0, most));
        for (var rule : rules) {
            var since = now.minus(rule.window());
            if (recent.size() >= rule.max() && !recent.get(rule.max() - 1).isBefore(since)) {
                var wait = DurationText.waitOf(Duration.between(now, recent.get(rule.max() - 1).plus(rule.window())));
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, refusal.apply(rule, wait));
            }
        }
    }
}
