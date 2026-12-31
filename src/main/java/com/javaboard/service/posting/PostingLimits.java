package com.javaboard.service.posting;

import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.service.settings.DisplayTime;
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
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.stream.Stream;

/**
 * Refuses writing past the limits of {@link PostingSettings} and {@link NewMemberSettings} with 429 and from when
 * they may write ({@link PostingWait}). Called before a post, reply, comment or message is saved, and {@link #waiting}
 * already before it is written. Counts the board audit log (posts and comments written, deleted ones too), so
 * deleting, signing in again or another server do not reset it. Members: the wait after signing up, the member rules,
 * and while new the new-member rules too; visitors: the rules per IP and for all visitors. Board managers and
 * administrator accounts are not limited.
 */
@Service
public class PostingLimits {

    private static final String AGAIN = "다시 쓸 수 있습니다.";

    private final PostingSettings settings;
    private final NewMemberSettings newMembers;
    private final BoardAuditLogRepository logs;
    private final MemberRecords users;
    private final AdminAccounts admins;
    private final MemberLevelGuard levels;
    private final MemberWriteGate gate;
    private final DisplayTime times;
    private final List<WritingStop> stops;

    public PostingLimits(PostingSettings settings, NewMemberSettings newMembers, BoardAuditLogRepository logs,
                         MemberRecords users, AdminAccounts admins, MemberLevelGuard levels, MemberWriteGate gate,
                         DisplayTime times, List<WritingStop> stops) {
        this.stops = stops;
        this.times = times;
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
        if (memberId != null && !manager && admins.of(memberId).isEmpty()) {
            // The member's requests at the same moment are counted one after another (call it in the saving transaction).
            gate.hold(memberId);
        }
        refuse(waiting(kind, memberId, manager));
    }

    /**
     * What {@link #check} would refuse with now, asked before anything is written; empty when they may write. When
     * several rules are full, the one that lasts longest: after it they really may.
     */
    @Transactional(readOnly = true)
    public Optional<PostingWait> waiting(PostingKind kind, Long memberId, boolean manager) {
        if (manager) {
            return Optional.empty();
        }
        if (memberId == null) {
            return visitorWaiting(kind);
        }
        var joined = joinedAt(memberId);
        var wait = sinceJoining(kind, joined).or(() -> {
            BiFunction<Instant, PageRequest, List<Instant>> written =
                    (since, page) -> logs.findTimesByUser(memberId, kind.actions(), since, page);
            var newcomer = isNew(joined) ? newMembers.rules(kind) : List.<RateRule>of();
            return full(Stream.concat(settings.rules(kind, Audience.MEMBER).stream(), newcomer.stream()).toList(), written)
                    .map(full -> wait(full.until(), (newcomer.contains(full.rule())
                            ? "가입 후 " + newMembers.days() + "일 동안은 " : "") + upTo(full.rule()), AGAIN));
        });
        for (var stop : stops) {
            var stopped = kind == PostingKind.MESSAGE ? Optional.<PostingWait>empty()
                    : stop.of(memberId).map(found -> wait(found.until(), found.reason(), AGAIN));
            wait = Stream.concat(wait.stream(), stopped.stream()).max(Comparator.comparing(PostingWait::until));
        }
        // Asked last: hardly anyone waits, and administrators are few.
        return wait.filter(found -> admins.of(memberId).isEmpty());
    }

    private Optional<PostingWait> visitorWaiting(PostingKind kind) {
        var ip = AuditRecorder.currentOrigin().ipAddress();
        var own = ip == null ? Optional.<PostingWait>empty()
                : full(settings.rules(kind, Audience.VISITOR_IP),
                        (since, page) -> logs.findTimesByVisitorIp(ip, kind.actions(), since, page))
                        .map(full -> wait(full.until(), upTo(full.rule()), AGAIN));
        return own.or(() -> full(settings.rules(kind, Audience.VISITORS),
                (since, page) -> logs.findTimesByVisitors(kind.actions(), since, page))
                .map(full -> wait(full.until(), "지금은 비회원 " + kind.subject() + " 많아 잠시 쓸 수 없습니다.", AGAIN)));
    }

    /**
     * Refuses a level-1 member, or one who signed up too recently, to send messages (messages need level 2). Holds the
     * member's {@link MemberWriteGate} first, so the daily limit counted next in the sending transaction sees the
     * messages of the member's other requests at the same moment.
     */
    @Transactional
    public void requireMessageWaited(Long memberId) {
        gate.hold(memberId);
        requireMessagesOpen(memberId);
    }

    /** {@link #requireMessageWaited} asked before a message is written: nothing is held. */
    @Transactional(readOnly = true)
    public void requireMessagesOpen(Long memberId) {
        if (admins.of(memberId).isEmpty()) {
            levels.requireMember(memberId);
            refuse(sinceJoining(PostingKind.MESSAGE, joinedAt(memberId)));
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

    private Optional<PostingWait> sinceJoining(PostingKind kind, Instant joined) {
        var needed = newMembers.waitAfterSignUp(kind);
        var allowed = joined.plus(needed);
        return Instant.now().isBefore(allowed)
                ? Optional.of(wait(allowed, "가입 후 " + DurationText.subject(needed) + " 지나야 " + kind.object()
                        + " 쓸 수 있습니다.", "쓸 수 있습니다."))
                : Optional.empty();
    }

    private PostingWait wait(Instant until, String reason, String may) {
        return new PostingWait(until, reason, times.from(until), may);
    }

    private static String upTo(RateRule rule) {
        return rule.sentence() + "까지 쓸 수 있습니다.";
    }

    private static void refuse(Optional<PostingWait> waiting) {
        waiting.ifPresent(wait -> {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, wait.message());
        });
    }

    /** A rule that is used up, and when it has room again. */
    private record Full(RateRule rule, Instant until) {
    }

    /**
     * The full rule (the newest {@code max} times within its window) that lasts longest. One query reads the newest
     * times within the longest window, as many as the largest rule allows.
     */
    private static Optional<Full> full(List<RateRule> rules, BiFunction<Instant, PageRequest, List<Instant>> times) {
        if (rules.isEmpty()) {
            return Optional.empty();
        }
        var now = Instant.now();
        var longest = rules.stream().map(RateRule::window).max(Duration::compareTo).orElseThrow();
        int most = rules.stream().mapToInt(RateRule::max).max().orElseThrow();
        var recent = times.apply(now.minus(longest), PageRequest.of(0, most));
        return rules.stream().filter(rule -> recent.size() >= rule.max())
                .map(rule -> new Full(rule, recent.get(rule.max() - 1).plus(rule.window())))
                .filter(full -> full.until().isAfter(now))
                .max(Comparator.comparing(Full::until));
    }
}
