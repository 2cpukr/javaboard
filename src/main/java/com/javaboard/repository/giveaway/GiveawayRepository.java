package com.javaboard.repository.giveaway;

import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface GiveawayRepository extends JpaRepository<Giveaway, Long> {

    Optional<Giveaway> findByArticleId(Long articleId);

    boolean existsByArticleId(Long articleId);

    /** The post's giveaway with its row locked: applications and the draw of one giveaway never interleave. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Giveaway g where g.articleId = :articleId")
    Optional<Giveaway> lockByArticleId(@Param("articleId") Long articleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Giveaway g where g.id = :id")
    Optional<Giveaway> lock(@Param("id") Long id);

    /** Whether the giveaway's post can still be read by those who applied and its author is still an active member. */
    @Query("select count(a) > 0 from Article a join a.author u where a.id = :#{#giveaway.articleId} "
            + "and a.board.id = :#{#giveaway.boardId} and a.secret = false "
            + "and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE")
    boolean isOffered(@Param("giveaway") Giveaway giveaway);

    /** The boards that have any giveaway. */
    @Query("select distinct g.boardId from Giveaway g")
    List<Long> findBoardIds();

    /** Open giveaways whose period is over (the draw job), oldest end first. */
    @Query("select g.id from Giveaway g where g.status = :status and g.endsAt <= :now order by g.endsAt")
    List<Long> findDue(@Param("status") GiveawayStatus status, @Param("now") Instant now, Limit limit);

}
