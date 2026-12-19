package com.javaboard.service.giveaway;

import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayEntry;
import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.domain.giveaway.GiveawayStatus;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointQueryService;
import com.javaboard.service.point.PointSettings;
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
import java.util.ArrayList;
import java.util.Collections;

/**
 * Deciding a giveaway's winners, once, with its row locked. First come: the earliest applicants (drawn as soon as it is
 * full, or at its end with whoever applied). Random: shuffled with a secure random source at its end (checked every
 * minute); nobody may draw again. A winner must still hold what the giveaway costs, or the next applicant takes the
 * place. Then the points move (user decision 2026-12-19): each winner pays the cost, which is gone; each other
 * applicant pays the fee fixed on the giveaway (what they still hold at most), and the author earns what was paid.
 * Winners get a notification; the post shows their names.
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

    public GiveawayDraw(GiveawayRepository giveaways, GiveawayEntryRepository entries, PointLedger ledger,
                        PointQueryService balances, PointSettings points, NotificationService notifications,
                        BoardDirectory boards, EntityManager entityManager, TransactionTemplate transactions) {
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

    /** Draws every giveaway whose period is over, each in its own transaction. */
    @Scheduled(cron = "${javaboard.giveaway.draw-cron:30 * * * * *}")
    @JobLabel("나눔 추첨")
    public void drawDue() {
        for (var id : giveaways.findDue(GiveawayStatus.OPEN, Instant.now(), Limit.of(BATCH))) {
            try {
                transactions.executeWithoutResult(status -> giveaways.lock(id).ifPresent(giveaway -> {
                    var now = Instant.now();
                    if (giveaway.getStatus() == GiveawayStatus.OPEN && !now.isBefore(giveaway.getEndsAt())) {
                        draw(giveaway, now);
                    }
                }));
            } catch (RuntimeException e) {
                log.warn("Giveaway {} could not be drawn: {}", id, e.toString());
            }
        }
    }

    /** Picks the winners of a locked, open giveaway and moves the points; in the caller's transaction. */
    @Transactional
    public void draw(Giveaway giveaway, Instant now) {
        var applied = entries.findByGiveawayIdOrderByIdAsc(giveaway.getId());
        var order = new ArrayList<>(applied);
        if (giveaway.getMethod() == GiveawayMethod.RANDOM) {
            Collections.shuffle(order, random);
        }
        boolean charging = points.enabled();
        var winners = new ArrayList<GiveawayEntry>();
        var others = new ArrayList<GiveawayEntry>();
        for (var entry : order) {
            if (winners.size() < giveaway.getWinners() && (!charging || canPay(entry.getUserId(), giveaway.getCostPoints()))) {
                winners.add(entry);
            } else {
                others.add(entry);
            }
        }
        winners.forEach(GiveawayEntry::win);
        giveaway.drawn(now);
        var refId = String.valueOf(giveaway.getArticleId());
        if (charging) {
            for (var winner : winners) {
                ledger.apply(new PointChange(winner.getUserId(), PointEntryType.USE, -giveaway.getCostPoints(),
                        PointReason.GIVEAWAY_WIN, refId, giveaway.getBoardId(), null, false, false));
            }
            long earned = 0;
            for (var other : others) {
                long fee = Math.min(giveaway.getLoserFee(), Math.max(0, balance(other.getUserId())));
                if (fee > 0) {
                    ledger.apply(new PointChange(other.getUserId(), PointEntryType.USE, -fee, PointReason.GIVEAWAY_FEE,
                            refId, giveaway.getBoardId(), null, false, false));
                    earned += fee;
                }
            }
            ledger.apply(new PointChange(giveaway.getAuthorId(), PointEntryType.EARN, earned,
                    PointReason.GIVEAWAY_INCOME, refId, giveaway.getBoardId(), null, false, false));
        }
        var title = entityManager.createQuery("select a.title from Article a where a.id = :id", String.class)
                .setParameter("id", giveaway.getArticleId()).getResultStream().findFirst().orElse("");
        var code = boards.byId(giveaway.getBoardId()).map(board -> board.code()).orElse("");
        var link = "/boards/" + code + "/" + giveaway.getArticleId() + "#giveaway";
        for (var winner : winners) {
            notifications.notify(winner.getUserId(), NotificationType.GIVEAWAY, giveaway.getAuthorId(),
                    giveaway.getArticleId(), link, title);
        }
    }

    /** Whether the member won the giveaway. */
    public boolean won(Long giveawayId, Long memberId) {
        return entries.findByGiveawayIdAndUserId(giveawayId, memberId).map(GiveawayEntry::isWinner).orElse(false);
    }

    private boolean canPay(Long userId, long cost) {
        return cost == 0 || balance(userId) >= cost;
    }

    private long balance(Long userId) {
        return balances.balance(userId).orElse(0L);
    }
}
