package com.javaboard.repository.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVote;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyVoteRepository extends JpaRepository<DailyVote, Long> {

    Optional<DailyVote> findByVoteDate(LocalDate day);

    /** The last one hung by that day. */
    Optional<DailyVote> findFirstByVoteDateLessThanEqualOrderByVoteDateDesc(LocalDate day);

    /** The last one hung by that day whose words may be shown again. */
    Optional<DailyVote> findFirstByHiddenFalseAndVoteDateLessThanEqualOrderByVoteDateDesc(LocalDate day);

    /** The vote that came from the candidate. */
    Optional<DailyVote> findByCandidateId(Long candidateId);

    /** Hides or shows the vote that came from the candidate; its counts stay as they are. */
    @Modifying(flushAutomatically = true)
    @Query("update DailyVote v set v.hidden = :hidden where v.candidateId = :candidate")
    int hideOf(@Param("candidate") Long candidate, @Param("hidden") boolean hidden);

    /** Those hung before {@code day} are over for good. */
    @Modifying
    @Query("update DailyVote v set v.ended = true where v.ended = false and v.voteDate < :day")
    int endBefore(@Param("day") LocalDate day);

    /** Past votes, the latest first. */
    List<DailyVote> findByVoteDateBeforeOrderByVoteDateDesc(LocalDate day, Limit limit);

    /** The last question taken from the stock. */
    @Query("select max(v.stockNo) from DailyVote v")
    Optional<Integer> lastStockNo();

    @Modifying
    @Query("update DailyVote v set v.votesA = v.votesA + 1 where v.id = :id")
    int countA(@Param("id") Long id);

    @Modifying
    @Query("update DailyVote v set v.votesB = v.votesB + 1 where v.id = :id")
    int countB(@Param("id") Long id);
}
