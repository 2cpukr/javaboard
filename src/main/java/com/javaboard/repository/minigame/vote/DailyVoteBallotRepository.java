package com.javaboard.repository.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteBallot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface DailyVoteBallotRepository extends JpaRepository<DailyVoteBallot, Long> {

    Optional<DailyVoteBallot> findByVoteIdAndUserId(Long voteId, Long userId);

    @Modifying
    @Query("delete from DailyVoteBallot b where b.voteId = :vote")
    int deleteOf(@Param("vote") Long vote);

    /** Who chose what in votes hung before {@code day}. */
    @Modifying
    @Query("delete from DailyVoteBallot b where b.voteId in (select v.id from DailyVote v where v.voteDate < :day)")
    int deleteBefore(@Param("day") LocalDate day);
}
