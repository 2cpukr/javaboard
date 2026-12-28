package com.javaboard.repository.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteMark;
import com.javaboard.domain.minigame.vote.DailyVoteMark.Kind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface DailyVoteMarkRepository extends JpaRepository<DailyVoteMark, Long> {

    Optional<DailyVoteMark> findByCandidateIdAndUserIdAndKind(Long candidateId, Long userId, Kind kind);

    long countByUserIdAndKindAndCreatedAtGreaterThanEqual(Long userId, Kind kind, Instant from);

    /** Which of these candidates the member marked. */
    @Query("select m.candidateId from DailyVoteMark m where m.userId = :user and m.kind = :kind and m.candidateId in :candidates")
    Set<Long> markedBy(@Param("user") Long user, @Param("kind") Kind kind, @Param("candidates") Collection<Long> candidates);

    /** Who marked the candidate, first come first. */
    @Query("select m.userId from DailyVoteMark m where m.candidateId = :candidate and m.kind = :kind order by m.id")
    List<Long> usersOf(@Param("candidate") Long candidate, @Param("kind") Kind kind);

    @Modifying(flushAutomatically = true)
    @Query("delete from DailyVoteMark m where m.candidateId = :candidate")
    int deleteOf(@Param("candidate") Long candidate);

    /** Who recommended the missed ones: only how many is kept. */
    @Modifying(flushAutomatically = true)
    @Query("delete from DailyVoteMark m where m.candidateId in (select c.id from DailyVoteCandidate c "
            + "where c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.MISSED)")
    int deleteOfMissed();

    /** The marks of candidates closed before {@code day}. */
    @Modifying(flushAutomatically = true)
    @Query("delete from DailyVoteMark m where m.candidateId in (select c.id from DailyVoteCandidate c where c.closedAt < :day)")
    int deleteOfClosed(@Param("day") Instant day);
}
