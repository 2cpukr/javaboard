package com.javaboard.repository.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DailyVoteCandidateRepository extends JpaRepository<DailyVoteCandidate, Long> {

    /** One candidate's text with its writer's nickname, for the administrator's word search. */
    record CandidateText(Long id, String choiceA, String choiceB, String nickname, Instant createdAt) {
    }

    /** Most recommended first, the older one first among equals: the order they are hung in. */
    Page<DailyVoteCandidate> findByStatusOrderByRecommendsDescIdAsc(Status status, Pageable page);

    @Query("select c.id from DailyVoteCandidate c where c.status = :status and c.recommends >= :least "
            + "order by c.recommends desc, c.id asc")
    List<Long> best(@Param("status") Status status, @Param("least") int least, Limit limit);

    /** The candidate locked, so recommends, reports and the pick of one candidate go one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from DailyVoteCandidate c where c.id = :id")
    Optional<DailyVoteCandidate> findLocked(@Param("id") Long id);

    boolean existsByAuthorIdAndCreatedAtAfter(Long authorId, Instant after);

    /** Whether the same two (either way round, letters in any case) already wait, not counting {@code but}. */
    @Query("select count(c) > 0 from DailyVoteCandidate c where c.status = :status and c.id <> :but and "
            + "((lower(c.choiceA) = :a and lower(c.choiceB) = :b) or (lower(c.choiceA) = :b and lower(c.choiceB) = :a))")
    boolean existsSame(@Param("status") Status status, @Param("a") String a, @Param("b") String b,
                       @Param("but") Long but);

    @Query("select new com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository$CandidateText(c.id, c.choiceA, "
            + "c.choiceB, p.nickname, c.createdAt) from DailyVoteCandidate c join UserProfile p on p.userId = c.authorId "
            + "where c.id < :before and c.status <> :removed order by c.id desc")
    List<CandidateText> findTextsBefore(@Param("before") Long before, @Param("removed") Status removed, Limit limit);

    @Modifying
    @Query("delete from DailyVoteCandidate c where (c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.REMOVED and c.closedAt < :removed) "
            + "or (c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.PICKED and c.closedAt < :picked) or (c.closedAt is null and c.createdAt < :waiting)")
    int deleteOld(@Param("removed") Instant removed, @Param("picked") Instant picked, @Param("waiting") Instant waiting);

    /** Who put the candidates up. */
    @Query("select c.id, c.authorId from DailyVoteCandidate c where c.id in :ids")
    List<Object[]> authorsOf(@Param("ids") Collection<Long> ids);
}
