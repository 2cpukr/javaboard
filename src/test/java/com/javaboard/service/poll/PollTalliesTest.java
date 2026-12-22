package com.javaboard.service.poll;

import com.javaboard.repository.poll.PollVoteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A poll's votes are counted once for its readers in a few seconds, and again right after a vote. */
class PollTalliesTest {

    private final PollVoteRepository votes = mock(PollVoteRepository.class);

    @BeforeEach
    void count() {
        votes(3);
    }

    private void votes(long count) {
        when(votes.countByPollId(1L)).thenReturn(count);
        when(votes.countByOption(1L)).thenReturn(List.<Object[]>of(new Object[] {10L, count}));
    }

    @Test
    void readersShareOneCountUntilSomeoneVotes() {
        var tallies = new PollTallies(votes, Duration.ofMinutes(1));
        for (int reader = 0; reader < 5; reader++) {
            assertThat(tallies.of(1L)).isEqualTo(new PollTallies.Tally(3, Map.of(10L, 3L)));
        }
        verify(votes, times(1)).countByPollId(1L);
        verify(votes, times(1)).countByOption(1L);

        votes(4);
        tallies.onVoted(new PollVotedEvent(2L));
        assertThat(tallies.of(1L).voters()).as("a vote on another poll").isEqualTo(3);
        tallies.onVoted(new PollVotedEvent(1L));
        assertThat(tallies.of(1L)).isEqualTo(new PollTallies.Tally(4, Map.of(10L, 4L)));
    }

    @Test
    void aCountReadBeforeAVoteIsNotKeptAfterIt() {
        var tallies = new PollTallies(votes, Duration.ofMinutes(1));
        when(votes.countByPollId(1L)).thenAnswer(call -> {
            tallies.onVoted(new PollVotedEvent(1L));
            return 3L;
        }).thenReturn(4L);
        assertThat(tallies.of(1L).voters()).isEqualTo(3);
        assertThat(tallies.of(1L).voters()).as("counted again").isEqualTo(4);
    }

    @Test
    void keepingCanBeTurnedOff() {
        var tallies = new PollTallies(votes, Duration.ZERO);
        tallies.of(1L);
        tallies.of(1L);
        verify(votes, times(2)).countByPollId(1L);
    }
}
