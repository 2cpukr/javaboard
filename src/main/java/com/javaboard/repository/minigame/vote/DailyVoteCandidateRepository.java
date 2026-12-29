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

    /**
     * The waiting ones, most recommended first and the older one first among equals: the order they are hung in. Closed ones
     * come last, and only to their member ({@code viewer}) and, {@code all}, to administrators.
     */
    @Query("select c from DailyVoteCandidate c where c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.WAITING "
            + "and (c.hidden = false or :all = true or c.authorId = :viewer) order by c.hidden, c.recommends desc, c.id")
    Page<DailyVoteCandidate> waiting(@Param("viewer") Long viewer, @Param("all") boolean all, Pageable page);

    /** Those that were not picked in their time, the newest first; closed ones as in {@link #waiting}. */
    @Query("select c from DailyVoteCandidate c where c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.MISSED "
            + "and (c.hidden = false or :all = true or c.authorId = :viewer) order by c.id desc")
    Page<DailyVoteCandidate> missed(@Param("viewer") Long viewer, @Param("all") boolean all, Pageable page);

    @Query("select c.id from DailyVoteCandidate c where c.status = :status and c.hidden = false and c.recommends >= :least "
            + "order by c.recommends desc, c.id asc")
    List<Long> best(@Param("status") Status status, @Param("least") int least, Limit limit);

    /** The candidate locked, so recommends, reports and the pick of one candidate go one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from DailyVoteCandidate c where c.id = :id")
    Optional<DailyVoteCandidate> findLocked(@Param("id") Long id);

    /** When the member put up their last one, also one that was taken down; empty when none is kept. */
    @Query("select max(c.createdAt) from DailyVoteCandidate c where c.authorId = :authorId")
    Optional<Instant> lastPutUp(@Param("authorId") Long authorId);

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
            + "or (c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.PICKED and c.closedAt < :picked)")
    int deleteOld(@Param("removed") Instant removed, @Param("picked") Instant picked);

    /** Those that waited since before {@code waiting} are missed. */
    @Modifying
    @Query("update DailyVoteCandidate c set c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.MISSED, c.closedAt = :now "
            + "where c.status = com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.WAITING and c.createdAt < :waiting")
    int miss(@Param("waiting") Instant waiting, @Param("now") Instant now);

    /** Who put the candidates up. */
    @Query("select c.id, c.authorId from DailyVoteCandidate c where c.id in :ids")
    List<Object[]> authorsOf(@Param("ids") Collection<Long> ids);
}
