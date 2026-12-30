package com.javaboard.service.giveaway;

import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayEntry;
import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.domain.giveaway.GiveawayStatus;
import com.javaboard.domain.giveaway.Ladder;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointQueryService;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.service.system.JobLabel;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Deciding a giveaway's winners, once, with its row locked. First come: the earliest applicants (drawn as soon as it is
 * full, or at its end with whoever applied). Random: shuffled with a secure random source at its end (checked every
 * minute); nobody may draw again. A winner must still hold what the giveaway costs, or the next applicant takes the
 * place. Then the points move (user decision 2026-12-19): each winner pays the cost, which is gone; each other
 * applicant of a random one pays the fee fixed on the giveaway (what they still hold at most), and the author earns
 * what was paid; first come, the winners paid when applying ({@link GiveawayPoints}) and the others pay nothing.
 * Winners get a notification; the post shows their names. A ladder (사다리) instead gives every entrant one of its
 * results by a ladder drawn here, without points, and tells every entrant. Members who withdrew or were blocked after
 * applying are left out: they win nothing and pay nothing. When its author has withdrawn or is blocked,
 * or its post has become secret, there is nobody to give and nothing the applicants can read: it is called off instead,
 * without moving any points.
 */
@Service
public class GiveawayDraw {

    private static final Logger log = LoggerFactory.getLogger(GiveawayDraw.class);
    private static final int BATCH = 50;

    private final SecureRandom random = new SecureRandom();
    private final GiveawayRepository giveaways;
    private final GiveawayEntryRepository entries;
    private final PointLedger ledger;
    private final PointQueryService balances;
    private final PointSettings points;
    private final NotificationService notifications;
    private final BoardDirectory boards;
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;
    private final SiteRestrictions restrictions;
    private final GiveawayPoints payments;

    public GiveawayDraw(GiveawayRepository giveaways, GiveawayEntryRepository entries, PointLedger ledger,
                        PointQueryService balances, PointSettings points, NotificationService notifications,
                        BoardDirectory boards, EntityManager entityManager, TransactionTemplate transactions,
                        SiteRestrictions restrictions, GiveawayPoints payments) {
        this.payments = payments;
        this.restrictions = restrictions;
        this.giveaways = giveaways;
        this.entries = entries;
        this.ledger = ledger;
        this.balances = balances;
        this.points = points;
        this.notifications = notifications;
        this.boards = boards;
        this.entityManager = entityManager;
        this.transactions = transactions;
    }

    /** Draws every giveaway whose period is over, each in its own transaction; while the site is read-only they wait. */
    @Scheduled(cron = "${javaboard.giveaway.draw-cron:30 * * * * *}")
    @JobLabel(value = "추첨", frequent = true)
    public void drawDue() {
        if (restrictions.readOnly()) {
            return;
        }
        for (var id : giveaways.findDue(GiveawayStatus.OPEN, Instant.now(), Limit.of(BATCH))) {
            try {
                transactions.executeWithoutResult(status -> giveaways.lock(id).ifPresent(giveaway -> {
                    var now = Instant.now();
                    if (giveaway.getStatus() == GiveawayStatus.OPEN && !now.isBefore(giveaway.getEndsAt())) {
                        if (giveaways.isOffered(giveaway)) {
                            draw(giveaway, now);
                        } else {
                            callOff(giveaway);
                        }
                    }
                }));
            } catch (RuntimeException e) {
                log.warn("Giveaway {} could not be drawn: {}", id, e.toString());
            }
        }
    }

    /**
     * Calls a locked, open giveaway off: nothing is charged, what was paid when applying is given back, its applications stay so the post shows it as it was, and
     * those who applied are told (user decision 2026-12-30), without the title and the address of a post that became
     * secret; in the caller's transaction.
     */
    @Transactional
    public void callOff(Giveaway giveaway) {
        giveaway.cancel();
        payments.refund(giveaway, entries.findByGiveawayIdOrderByIdAsc(giveaway.getId()));
        var post = post(giveaway);
        var link = post.secret() ? "/boards/" + post.boardCode() : post.link();
        var about = post.secret() ? "글이 비밀글로 바뀌었습니다." : post.title();
        // In the members' order, so that two at once cannot wait for each other.
        entries.findActive(giveaway.getId()).stream().map(GiveawayEntry::getUserId).sorted().forEach(memberId ->
                notifications.notify(memberId, NotificationType.GIVEAWAY_CANCELED, null, giveaway.getArticleId(), link, about));
    }

    /** Picks the winners of a locked, open giveaway and moves the points; in the caller's transaction. */
    @Transactional
    public void draw(Giveaway giveaway, Instant now) {
        var applied = entries.findActive(giveaway.getId());
        if (giveaway.getMethod() == GiveawayMethod.LADDER) {
            drawLadder(giveaway, applied, now);
            return;
        }
        var order = new ArrayList<>(applied);
        if (giveaway.getMethod() == GiveawayMethod.RANDOM) {
            Collections.shuffle(order, random);
        }
        boolean charging = points.enabled();
        // Every applicant's points in one query per thousand, not one per applicant.
        var held = charging ? balances.balances(order.stream().map(GiveawayEntry::getUserId).toList()) : Map.<Long, Long>of();
        var winners = new ArrayList<GiveawayEntry>();
        var others = new ArrayList<GiveawayEntry>();
        for (var entry : order) {
            long cost = giveaway.getCostPoints();
            boolean canPay = !charging || cost == 0 || entry.getPaidPoints() > 0 || held.getOrDefault(entry.getUserId(), 0L) >= cost;
            if (winners.size() < giveaway.getWinners() && canPay) {
                winners.add(entry);
            } else {
                others.add(entry);
            }
        }
        winners.forEach(GiveawayEntry::win);
        // Paid when applying but left out: blocked since.
        payments.refund(giveaway, entries.findByGiveawayIdOrderByIdAsc(giveaway.getId()).stream()
                .filter(entry -> !entry.isWinner()).toList());
        giveaway.drawn(now);
        if (charging) {
            var refId = String.valueOf(giveaway.getArticleId());
            var changes = new ArrayList<PointChange>();
            for (var winner : winners) {
                if (winner.getPaidPoints() > 0) {
                    continue;
                }
                changes.add(new PointChange(winner.getUserId(), PointEntryType.USE, -giveaway.getCostPoints(),
                        PointReason.GIVEAWAY_WIN, refId, giveaway.getBoardId(), null, false, false));
            }
            long earned = 0;
            for (var other : others) {
                long fee = Math.min(giveaway.getLoserFee(), Math.max(0, held.getOrDefault(other.getUserId(), 0L)));
                if (fee > 0) {
                    changes.add(new PointChange(other.getUserId(), PointEntryType.USE, -fee, PointReason.GIVEAWAY_FEE,
                            refId, giveaway.getBoardId(), null, false, false));
                    earned += fee;
                }
            }
            changes.add(new PointChange(giveaway.getAuthorId(), PointEntryType.EARN, earned,
                    PointReason.GIVEAWAY_INCOME, refId, giveaway.getBoardId(), null, false, false));
            // All the members at once: a few queries for the locks and what they can spend, then one row each.
            ledger.applyAll(changes);
        }
        notifyAll(giveaway, winners);
    }

    /**
     * A ladder: drawn once with as many lanes as results, only now, so nobody could know where a lane ends when
     * choosing it; each entrant gets the result their lane ends at. An entrant without a lane gets one of those left.
     * No points move; every entrant is told.
     */
    private void drawLadder(Giveaway giveaway, List<GiveawayEntry> applied, Instant now) {
        int lanes = giveaway.ladderResultList().size();
        var ladder = Ladder.draw(lanes, random);
        var left = freeLanes(applied, lanes);
        for (var entry : applied) {
            var lane = entry.getLadderLane() != null ? entry.getLadderLane() : left.poll();
            if (lane != null) {
                entry.ladder(lane, ladder.follow(lane));
            }
        }
        giveaway.ladderDrawn(ladder);
        giveaway.drawn(now);
        notifyAll(giveaway, applied);
    }

    /** The lanes of a ladder that none of these entrants chose, in random order. */
    ArrayDeque<Integer> freeLanes(List<GiveawayEntry> entrants, int lanes) {
        var free = new ArrayList<>(IntStream.range(0, lanes).boxed().toList());
        entrants.forEach(entry -> free.remove(entry.getLadderLane()));
        Collections.shuffle(free, random);
        return new ArrayDeque<>(free);
    }

    /** Tells the members (winners, or a ladder's entrants) that the post's giveaway was drawn. */
    private void notifyAll(Giveaway giveaway, List<GiveawayEntry> told) {
        var post = post(giveaway);
        for (var entry : told) {
            notifications.notify(entry.getUserId(), giveaway.getMethod() == GiveawayMethod.LADDER
                            ? NotificationType.LADDER : NotificationType.GIVEAWAY, giveaway.getAuthorId(),
                    giveaway.getArticleId(), post.link(), post.title());
        }
    }

    /** The giveaway's post as a notification names it. */
    private record Post(String boardCode, String title, boolean secret, String link) {
    }

    private Post post(Giveaway giveaway) {
        var found = entityManager.createQuery("select a.title, a.secret from Article a where a.id = :id", Object[].class)
                .setParameter("id", giveaway.getArticleId()).getResultStream().findFirst().orElse(new Object[]{"", false});
        var code = boards.byId(giveaway.getBoardId()).map(board -> board.code()).orElse("");
        return new Post(code, (String) found[0], (Boolean) found[1], PostLinks.post(code, giveaway.getArticleId()) + "#giveaway");
    }

    /** Whether the member won the giveaway. */
    public boolean won(Long giveawayId, Long memberId) {
        return entries.findByGiveawayIdAndUserId(giveawayId, memberId).map(GiveawayEntry::isWinner).orElse(false);
    }

}
