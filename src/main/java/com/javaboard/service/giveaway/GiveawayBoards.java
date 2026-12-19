package com.javaboard.service.giveaway;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.repository.common.EntityChanges;
import com.javaboard.repository.giveaway.GiveawayRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Which boards' posts may carry a giveaway: those that allow giveaways now, and those that have any (made before the
 * board switched them off; user decision 2026-12-19: those stay shown). Posts on other boards read no giveaway, so they
 * pay no query for it. The set of boards with giveaways is kept in server memory for
 * {@code javaboard.board.settings-cache-ttl} and dropped when a giveaway is saved or deleted through JPA.
 */
@Component
public class GiveawayBoards {

    private record Kept(Set<Long> boardIds, Instant until) {
    }

    private final GiveawayRepository giveaways;
    private final Duration ttl;
    private final AtomicLong changes = new AtomicLong();
    private volatile Kept kept;

    public GiveawayBoards(GiveawayRepository giveaways, EntityChanges entityChanges,
                          @Value("${javaboard.board.settings-cache-ttl:60s}") Duration ttl) {
        this.giveaways = giveaways;
        this.ttl = ttl;
        entityChanges.onChange(List.of(Giveaway.class), this::forget);
    }

    /** Whether a post on this board may carry a giveaway, so its page should read it. */
    public boolean mayHave(Board board) {
        return board.allowsGiveaways() || boardIds().contains(board.getId());
    }

    public void forget() {
        changes.incrementAndGet();
        kept = null;
    }

    private Set<Long> boardIds() {
        var now = Instant.now();
        var current = kept;
        if (current != null && now.isBefore(current.until())) {
            return current.boardIds();
        }
        long before = changes.get();
        var ids = Set.copyOf(giveaways.findBoardIds());
        if (changes.get() == before && !ttl.isZero()) {
            kept = new Kept(ids, now.plus(ttl));
        }
        return ids;
    }
}
