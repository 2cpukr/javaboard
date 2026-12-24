package com.javaboard.service.giveaway;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.repository.common.EntityChanges;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.common.KeptValue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Which boards' posts may carry a giveaway: those that allow giveaways now, and those that have any (made before the
 * board switched them off; user decision 2026-12-19: those stay shown). Posts on other boards read no giveaway, so they
 * pay no query for it. The set of boards with giveaways is kept in server memory for
 * {@code javaboard.board.settings-cache-ttl} and dropped when a giveaway is saved or deleted through JPA.
 */
@Component
public class GiveawayBoards {

    private final GiveawayRepository giveaways;
    private final KeptValue<Set<Long>> kept;

    public GiveawayBoards(GiveawayRepository giveaways, EntityChanges entityChanges,
                          @Value("${javaboard.board.settings-cache-ttl:60s}") Duration ttl) {
        this.giveaways = giveaways;
        this.kept = new KeptValue<>(ttl);
        entityChanges.onChange(List.of(Giveaway.class), this::forget);
    }

    /** Whether a post on this board may carry a giveaway, so its page should read it. */
    public boolean mayHave(Board board) {
        return board.allowsGiveaways() || boardIds().contains(board.getId());
    }

    public void forget() {
        kept.clear();
    }

    private Set<Long> boardIds() {
        return kept.get(() -> Set.copyOf(giveaways.findBoardIds()));
    }
}
