package com.javaboard.service.giveaway;

import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayEntry;
import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * What a first come giveaway costs, paid at the moment of applying since the place is decided then (user decision
 * 2026-12-30): nobody whose name was shown loses the place for having spent the points meanwhile. Given back when the
 * application is withdrawn, the giveaway is called off or its post is deleted before it was full. A random one moves
 * points only at the draw ({@link GiveawayDraw}).
 */
@Component
public class GiveawayPoints {

    private final PointLedger ledger;
    private final PointSettings points;

    public GiveawayPoints(PointLedger ledger, PointSettings points) {
        this.ledger = ledger;
        this.points = points;
    }

    /** Charges a new application; refused (403) when the member has too few points. */
    void charge(Giveaway giveaway, GiveawayEntry entry) {
        long cost = giveaway.getCostPoints();
        if (giveaway.getMethod() != GiveawayMethod.FIRST_COME || cost == 0 || !points.enabled()) {
            return;
        }
        ledger.apply(new PointChange(entry.getUserId(), PointEntryType.USE, -cost, PointReason.GIVEAWAY_WIN,
                String.valueOf(giveaway.getArticleId()), giveaway.getBoardId(), "선착순 신청", false, true));
        entry.paid(cost);
    }

    /** Gives back what these applications paid; those that paid nothing are passed over. */
    void refund(Giveaway giveaway, List<GiveawayEntry> entries) {
        var paid = entries.stream().filter(entry -> entry.getPaidPoints() > 0).toList();
        ledger.applyAll(paid.stream().map(entry -> new PointChange(entry.getUserId(), PointEntryType.CANCEL,
                entry.getPaidPoints(), PointReason.GIVEAWAY_WIN, String.valueOf(giveaway.getArticleId()),
                giveaway.getBoardId(), "선착순 신청 취소", false, false)).toList());
        paid.forEach(entry -> entry.paid(0));
    }
}
