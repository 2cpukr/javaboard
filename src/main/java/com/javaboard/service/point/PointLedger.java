package com.javaboard.service.point;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.domain.point.PointOnce;
import com.javaboard.domain.point.PointOnceId;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.repository.point.PointOnceRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The one place that changes a member's points ({@code users.points}) and writes {@code point_histories}, in the
 * caller's transaction with the member's row locked, so changes to one member never interleave. What is earned is
 * spent oldest-expiring first ({@code remaining_points}); a positive entry first pays back a negative balance, and a
 * charge or take-back larger than what is left makes the balance negative. Earned points stay valid for
 * {@code point.expire_days} from when they are earned.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PointLedger {

    private static final int MEMBERS_AT_ONCE = 500;
    /** The entries read first for a charge; enough for most. */
    static final int FIRST_ENTRIES = 100;
    private static final int ENTRIES_AT_ONCE = 1_000;
    static final String RETIRED = "보관 기간이 지나 소멸";

    private final EntityManager entityManager;
    private final PointHistoryRepository histories;
    private final PointOnceRepository onces;
    private final PointSettings settings;

    public PointLedger(EntityManager entityManager, PointHistoryRepository histories, PointOnceRepository onces,
                       PointSettings settings) {
        this.entityManager = entityManager;
        this.histories = histories;
        this.onces = onces;
        this.settings = settings;
    }

    /**
     * Applies the change; empty when there is nothing to do (zero points, a gone member, or a once-only change the
     * member already had). A {@link PointChange#requireBalance} charge the member cannot pay fails with 403.
     */
    public Optional<PointHistory> apply(PointChange change) {
        if (change.delta() == 0) {
            return Optional.empty();
        }
        var user = lockMember(change.userId());
        if (user == null) {
            return Optional.empty();
        }
        var once = change.once() ? new PointOnceId(user.getId(), change.reason(), change.refId()) : null;
        if (once != null && onces.existsById(once)) {
            return Optional.empty();
        }
        if (change.requireBalance() && change.delta() < 0 && user.getPoints() + change.delta() < 0) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "포인트가 부족합니다. (필요 " + -change.delta()
                    + "점, 보유 " + user.getPoints() + "점)");
        }
        if (once != null) {
            onces.save(new PointOnce(once));
        }
        return Optional.of(write(user, change, () -> spendable(user.getId(), -change.delta())));
    }

    /**
     * Applies many changes at once (a giveaway's fees): the members' rows are locked and read in one query per
     * {@value #MEMBERS_AT_ONCE} members, in id order, and what they can spend in one more, instead of a lock, a flush
     * and a read for each member. Only plain changes (not once-only, no balance required). Members already loaded in
     * this transaction are not re-read, so call it before reading them otherwise. Gone, withdrawn and purged members
     * and zero changes are skipped.
     */
    public void applyAll(List<PointChange> changes) {
        var shown = changes.stream().filter(change -> change.delta() != 0).toList();
        if (shown.stream().anyMatch(change -> change.once() || change.requireBalance())) {
            throw new IllegalArgumentException("applyAll takes plain changes only");
        }
        var ids = shown.stream().map(PointChange::userId).distinct().sorted().toList();
        if (ids.isEmpty()) {
            return;
        }
        entityManager.flush();
        var users = new HashMap<Long, User>();
        var spendable = new HashMap<Long, List<PointHistory>>();
        for (int from = 0; from < ids.size(); from += MEMBERS_AT_ONCE) {
            var some = ids.subList(from, Math.min(ids.size(), from + MEMBERS_AT_ONCE));
            entityManager.createQuery("select u from User u where u.id in :ids and u.status <> :withdrawn order by u.id",
                            User.class)
                    .setParameter("ids", some).setParameter("withdrawn", MemberStatus.WITHDRAWN).setLockMode(LockModeType.PESSIMISTIC_WRITE)
                    .getResultList().forEach(user -> users.put(user.getId(), user));
            if (shown.stream().anyMatch(change -> change.delta() < 0 && some.contains(change.userId()))) {
                histories.findSpendableOf(some).forEach(entry ->
                        spendable.computeIfAbsent(entry.getUser().getId(), id -> new ArrayList<>()).add(entry));
            }
        }
        for (var change : shown) {
            var user = users.get(change.userId());
            if (user != null) {
                write(user, change, () -> spendable.getOrDefault(user.getId(), List.of()));
            }
        }
    }

    /**
     * Takes back what the member still holds from one reason and target (what was given, less what was already taken
     * back), as a {@link PointEntryType#CANCEL} entry; nothing when it was never given or already taken back.
     */
    public Optional<PointHistory> takeBack(Long userId, PointReason reason, String refId, Long boardId) {
        var user = lockMember(userId);
        if (user == null) {
            return Optional.empty();
        }
        long held = histories.sumFor(userId, reason.refType(), refId, reason.name());
        if (held == 0) {
            return Optional.empty();
        }
        return Optional.of(write(user, new PointChange(userId, PointEntryType.CANCEL, -held, reason, refId, boardId,
                reason.label() + " 회수", false, false), () -> spendable(userId, held)));
    }

    /** {@link #takeBack} of points that were given; what the member paid is not given back. */
    public Optional<PointHistory> takeBackGiven(Long userId, PointReason reason, String refId, Long boardId) {
        return total(userId, reason, refId) > 0 ? takeBack(userId, reason, refId, boardId) : Optional.empty();
    }

    /** Whether the member already had their once-only change ({@link PointChange#once}, or {@link #note}) for this reason and target. */
    public boolean had(Long userId, PointReason reason, String refId) {
        return onces.existsById(new PointOnceId(userId, reason, refId));
    }

    /**
     * Notes the member as {@link #had} for the reason and target, for a change that comes more than once but is still to
     * be known when its entries are past the retention period. Call it after {@link #apply}, which locks the member.
     */
    public void note(Long userId, PointReason reason, String refId) {
        var once = new PointOnceId(userId, reason, refId);
        if (!onces.existsById(once)) {
            onces.save(new PointOnce(once));
        }
    }

    /** What one reason and target add up to for the member (e.g. a Q&A reward still held, negative). */
    public long total(Long userId, PointReason reason, String refId) {
        return histories.sumFor(userId, reason.refType(), refId, reason.name());
    }

    /**
     * Ends the validity of the member's entries due by {@code now} (spent ones too, so they are not due again): what is
     * left of each goes, as an {@link PointEntryType#EXPIRE} entry. Returns how much went.
     */
    public long expire(Long userId, Instant now) {
        var user = lock(userId);
        if (user == null) {
            return 0;
        }
        return expire(user, histories.findDueOf(userId, now), PointReason.EXPIRE.label());
    }

    /**
     * Ends the member's entries {@code ids} now, whatever their validity (their history month is past the retention
     * period, {@link PointRetention}): what is left of each goes, as an {@link PointEntryType#EXPIRE} entry described
     * {@value #RETIRED}. Returns how much went.
     */
    public long retire(Long userId, List<Long> ids) {
        var user = lock(userId);
        if (user == null) {
            return 0;
        }
        var entries = histories.findAllById(ids).stream()
                .filter(entry -> entry.getUser().getId().equals(userId) && !entry.getExpired()).toList();
        return expire(user, entries, RETIRED);
    }

    private long expire(User user, List<PointHistory> entries, String description) {
        long total = 0;
        for (var entry : entries) {
            long left = entry.expire();
            if (left > 0) {
                total += left;
                user.setPoints(user.getPoints() - left);
                histories.save(new PointHistory(user, PointEntryType.EXPIRE, -left, user.getPoints(), 0,
                        description, PointReason.EXPIRE, String.valueOf(entry.getId()), entry.getBoardId(), null));
            }
        }
        return total;
    }

    /**
     * The member's entries to spend {@code wanted} points from, oldest-expiring first: only as many as that takes (a
     * member may have tens of thousands of small ones), reading more at a time until they do or there are no more.
     */
    private List<PointHistory> spendable(Long userId, long wanted) {
        for (int limit = FIRST_ENTRIES; ; limit *= 8) {
            var entries = histories.findSpendable(userId, Limit.of(limit));
            if (entries.size() < limit || entries.stream().mapToLong(PointHistory::getRemainingPoints).sum() >= wanted) {
                return entries;
            }
        }
    }

    /**
     * Takes {@code wanted} points from the entries in order. Those spent up are updated together, not one by one, and
     * let go by the persistence context, so what is read of them later in the transaction is what was written.
     */
    private void spend(List<PointHistory> entries, long wanted) {
        var spentUp = new ArrayList<Long>();
        long left = wanted;
        for (var entry : entries) {
            long taken = entry.spend(left);
            left -= taken;
            if (taken > 0 && entry.getRemainingPoints() == 0) {
                entityManager.detach(entry);
                spentUp.add(entry.getId());
            }
            if (left == 0) {
                break;
            }
        }
        for (int from = 0; from < spentUp.size(); from += ENTRIES_AT_ONCE) {
            histories.spendUp(spentUp.subList(from, Math.min(spentUp.size(), from + ENTRIES_AT_ONCE)));
        }
    }

    private PointHistory write(User user, PointChange change, Supplier<List<PointHistory>> spendable) {
        long delta = change.delta();
        long after = user.getPoints() + delta;
        long remaining = 0;
        Instant expiresAt = null;
        if (delta > 0) {
            remaining = Math.min(delta, Math.max(0, after));
            int days = settings.expireDays();
            expiresAt = days > 0 ? Instant.now().plus(Duration.ofDays(days)) : null;
        } else {
            spend(spendable.get(), -delta);
        }
        user.setPoints(after);
        return histories.save(new PointHistory(user, change.type(), delta, after, remaining, change.text(),
                change.reason(), change.refId(), change.boardId(), expiresAt));
    }

    /**
     * {@link #lock} for what a member gains or gives back: {@code null} also when they withdrew or were purged, so
     * nothing new is written for them (a purge deleted their history and must not find it again).
     */
    private User lockMember(Long userId) {
        var user = lock(userId);
        return user == null || user.getStatus() == MemberStatus.WITHDRAWN ? null : user;
    }

    /** The member's row, re-read and locked until the transaction ends; {@code null} when the member is gone. */
    private User lock(Long userId) {
        var user = entityManager.find(User.class, userId);
        if (user == null) {
            return null;
        }
        entityManager.flush();
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        return user;
    }
}
