package com.javaboard.repository.poll;

import com.javaboard.domain.poll.Poll;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

public interface PollRepository extends JpaRepository<Poll, Long> {

    Optional<Poll> findByArticleId(Long articleId);

    boolean existsByArticleId(Long articleId);

    String ADMIN_FILTER = " where (:everyBoard = true or p.boardId in :boards) and (:board is null or p.boardId = :board)"
            + " and (:state = 'ALL' or (:state = 'OPEN' and p.endsAt > :now) or (:state = 'CLOSED' and p.endsAt <= :now))";

    /**
     * Polls for the admin list, newest first: on every board ({@code everyBoard}) or on {@code boards}, one board when
     * {@code board} is given, and by state ({@code ALL}, {@code OPEN}: not yet closed, {@code CLOSED}).
     */
    @Query(value = "select new com.javaboard.repository.poll.PollRow(p.id, p.articleId, p.boardId, p.title, p.startsAt, "
            + "p.endsAt, p.maxChoices) from Poll p" + ADMIN_FILTER + " order by p.id desc",
            countQuery = "select count(p) from Poll p" + ADMIN_FILTER)
    Page<PollRow> findAdminRows(@Param("everyBoard") boolean everyBoard, @Param("boards") Collection<Long> boards,
                                @Param("board") Long board, @Param("state") String state, @Param("now") Instant now,
                                Pageable pageable);
}
