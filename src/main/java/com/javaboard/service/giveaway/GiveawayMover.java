package com.javaboard.service.giveaway;

import com.javaboard.domain.giveaway.GiveawayEntry;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A moved post keeps its giveaway with its applications and winners. A copy gets none: two posts drawing the same
 * giveaway would charge its applicants twice.
 */
@Component
public class GiveawayMover {

    private final GiveawayRepository giveaways;
    private final GiveawayEntryRepository entries;

    public GiveawayMover(GiveawayRepository giveaways, GiveawayEntryRepository entries) {
        this.giveaways = giveaways;
        this.entries = entries;
    }

    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        if (!event.move()) {
            return;
        }
        giveaways.findByArticleId(event.sourceId()).ifPresent(giveaway -> {
            var moved = giveaways.saveAndFlush(giveaway.movedTo(event.target().getId(), event.copyId()));
            for (var entry : entries.findByGiveawayIdOrderByIdAsc(giveaway.getId())) {
                var copy = new GiveawayEntry(moved.getId(), entry.getUserId());
                if (entry.isWinner()) {
                    copy.win();
                }
                copy.paid(entry.getPaidPoints());
                copy.ladder(entry.getLadderLane(), entry.getLadderResult());
                entries.save(copy);
            }
        });
    }
}
