package com.javaboard.service.poll;

import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.service.common.IdCounts;
import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Map;

/**
 * How many voted on a poll and for what, kept for {@code javaboard.poll.tally-cache} (5 seconds, {@code 0s} off): a
 * post with a poll is counted again for its next reader only after that, not for each one. A vote on this server is
 * counted at once, so whoever voted sees it; on other servers it shows after at most that time.
 */
@Component
class PollTallies {

    private static final int MAX_KEPT = 500;

    /** @param byOption option id → votes; options nobody chose are missing */
    record Tally(long voters, Map<Long, Long> byOption) {
    }

    private final PollVoteRepository votes;
    private final RecentCache<Long, Tally> kept;
    /** Goes up with every vote, so a tally read before one is not kept after it. */
    private long generation;

    PollTallies(PollVoteRepository votes, @Value("${javaboard.poll.tally-cache:5s}") Duration timeToLive) {
        this.votes = votes;
        this.kept = new RecentCache<>(MAX_KEPT, timeToLive);
    }

    Tally of(Long pollId) {
        return kept.get(pollId).orElseGet(() -> {
            long readAt = generation();
            var tally = new Tally(votes.countByPollId(pollId), Map.copyOf(IdCounts.of(votes.countByOption(pollId))));
            keep(pollId, tally, readAt);
            return tally;
        });
    }

    private synchronized long generation() {
        return generation;
    }

    private synchronized void keep(Long pollId, Tally tally, long readAt) {
        if (readAt == generation) {
            kept.put(pollId, tally);
        }
    }

    @TransactionalEventListener(fallbackExecution = true)
    public synchronized void onVoted(PollVotedEvent event) {
        generation++;
        kept.removeIf(event.pollId()::equals);
    }
}
