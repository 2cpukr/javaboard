package com.javaboard.repository.poll;

import com.javaboard.domain.poll.PollVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PollVoteRepository extends JpaRepository<PollVote, Long> {

    boolean existsByPollId(Long pollId);

    /** Who voted in the poll. */
    @Query("select v.userId from PollVote v where v.pollId = :pollId")
    List<Long> findVoterIds(@Param("pollId") Long pollId);

    List<PollVote> findByPollId(Long pollId);

    long countByPollId(Long pollId);

    /** Voters per poll ({@code [pollId, count]}); polls nobody voted on are missing. */
    @Query("select v.pollId, count(v) from PollVote v where v.pollId in :pollIds group by v.pollId")
    List<Object[]> countByPolls(@Param("pollIds") java.util.Collection<Long> pollIds);

    Optional<PollVote> findByPollIdAndUserId(Long pollId, Long userId);

    /** Whether members other than {@code userId} voted. */
    boolean existsByPollIdAndUserIdNot(Long pollId, Long userId);

    /** Votes per option ({@code [optionId, count]}); options nobody chose are missing. */
    @Query("select o, count(v) from PollVote v join v.optionIds o where v.pollId = :pollId group by o")
    List<Object[]> countByOption(@Param("pollId") Long pollId);

    /** The chosen options of every vote on a poll (before {@link #deleteVotesOf}). */
    @Modifying
    @Query(value = "delete from poll_vote_options where vote_id in (select id from poll_votes where poll_id = :pollId)",
            nativeQuery = true)
    void deleteChoicesOf(@Param("pollId") Long pollId);

    @Modifying
    @Query("delete from PollVote v where v.pollId = :pollId")
    void deleteVotesOf(@Param("pollId") Long pollId);

    /** A member's chosen options on every poll (before {@link #deleteVotesBy}). */
    @Modifying
    @Query(value = "delete from poll_vote_options where vote_id in (select id from poll_votes where user_id = :userId)",
            nativeQuery = true)
    void deleteChoicesBy(@Param("userId") Long userId);

    @Modifying
    @Query("delete from PollVote v where v.userId = :userId")
    void deleteVotesBy(@Param("userId") Long userId);
}
