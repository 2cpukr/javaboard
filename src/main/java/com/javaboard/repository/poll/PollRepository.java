package com.javaboard.repository.poll;

import com.javaboard.domain.poll.Poll;
import com.javaboard.repository.board.PostText;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PollRepository extends JpaRepository<Poll, Long> {

    Optional<Poll> findByArticleId(Long articleId);

    boolean existsByArticleId(Long articleId);

    /**
     * Ids of polls that closed between {@code since} and {@code now} and whose close was not notified yet, oldest
     * first (a poll that closed long before, e.g. while the server was off for days, is not told).
     */
    @Query("select p.id from Poll p where p.closeNoticed = false and p.endsAt <= :now and p.endsAt > :since "
            + "order by p.endsAt")
    List<Long> findCloseUnnoticed(@Param("since") Instant since, @Param("now") Instant now, Pageable pageable);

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

    /** Polls below an id, newest first, with their questions as the text, for the administrator's word search. */
    @Query("select new com.javaboard.repository.board.PostText(p.id, p.title, a.id, a.title, b.code, b.name, p.createdAt, "
            + "b.id, a.secret, b.listScope) "
            + "from Poll p join Article a on a.id = p.articleId join a.board b where p.id < :before order by p.id desc")
    List<PostText> findQuestionsBefore(@Param("before") Long before, Limit limit);

    /** Poll choices below an id, newest first, with their labels as the text, for the administrator's word search. */
    @Query("select new com.javaboard.repository.board.PostText(o.id, o.label, a.id, a.title, b.code, b.name, p.createdAt, "
            + "b.id, a.secret, b.listScope) "
            + "from PollOption o join o.poll p join Article a on a.id = p.articleId join a.board b where o.id < :before "
            + "order by o.id desc")
    List<PostText> findChoicesBefore(@Param("before") Long before, Limit limit);
}
