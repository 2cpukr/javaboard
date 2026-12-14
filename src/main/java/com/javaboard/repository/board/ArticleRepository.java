package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArticleRepository extends JpaRepository<Article, Long>, JpaSpecificationExecutor<Article> {

    boolean existsByBoard_Id(Long boardId);

    List<Article> findByBoardAndNoticeTrueOrderByThreadNoAscReplyPathAsc(Board board);

    /** A board's posts written before this time, oldest first (a 상담 문의 board's posts past its retention). */
    List<Article> findByBoardAndCreatedAtBeforeOrderByIdAsc(Board board, Instant before, Pageable limit);

    /** The posts of one thread at or below {@code path} other than {@code id} (its replies, at any depth). */
    boolean existsByThreadNoAndReplyPathStartingWithAndIdNot(Long threadNo, String path, Long id);

    @Query("select a.replyPath from Article a where a.threadNo = :threadNo")
    List<String> findReplyPaths(Long threadNo);

    /** The thread's first post, locked so replies to the same thread pick their paths one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.threadNo = :threadNo and a.replyPath = ''")
    Optional<Article> lockThread(Long threadNo);

    /**
     * The post right after this one in the board's list order (older thread, or the next reply). The extra
     * {@code threadNo >=} bound lets the list index start at this post; with only the {@code or} PostgreSQL read the
     * board's whole index from the other end (load test: 0.14 s for a board of 100,000 posts, on every post page).
     */
    @Query("select a from Article a where a.board = :board and a.threadNo >= :threadNo and (a.threadNo > :threadNo "
            + "or (a.threadNo = :threadNo and a.replyPath > :replyPath)) order by a.threadNo, a.replyPath")
    List<Article> findAfter(Board board, Long threadNo, String replyPath, Pageable limit);

    /** The post right before this one in the board's list order (bounded like {@link #findAfter}). */
    @Query("select a from Article a where a.board = :board and a.threadNo <= :threadNo and (a.threadNo < :threadNo "
            + "or (a.threadNo = :threadNo and a.replyPath < :replyPath)) order by a.threadNo desc, a.replyPath desc")
    List<Article> findBefore(Board board, Long threadNo, String replyPath, Pageable limit);

    /**
     * The newest posts of one board, with their board; none on a board that lists only one's own posts. One board at a
     * time, so PostgreSQL reads its partition's newest index entries; for several boards at once it sorted all their
     * posts (load test: 0.1~0.5 s for 300,000 posts on every home page after a new post).
     */
    @Query("select a from Article a join fetch a.board where a.board.id = :boardId "
            + "and a.board.listScope = com.javaboard.domain.board.ListScope.ALL order by a.createdAt desc, a.id desc")
    List<Article> findRecent(Long boardId, Pageable limit);

    @Modifying
    @Query("update Article a set a.viewCount = a.viewCount + :count where a.id = :id")
    int addViews(Long id, int count);

    /** Makes a post secret or not without touching its change time (a board manager's step, not an edit). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.secret = :secret where a.id = :id")
    void markSecret(Long id, boolean secret);

    /** Adds to a post's recommend ({@code up}) and not-recommend ({@code down}) counts (negative to take away). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.recommendCount = a.recommendCount + :up, "
            + "a.disrecommendCount = a.disrecommendCount + :down where a.id = :id")
    void addVotes(Long id, int up, int down);

    /** A page of the board's plain list (notices left out), without counting the whole list. */
    List<Article> findByBoardAndNoticeFalse(Board board, Pageable page);

    long countByBoardAndNoticeFalse(Board board);

    /** Per board (of those given), how many posts the member wrote: rows of board id and count. */
    @Query("select a.board.id, count(a) from Article a where a.author.id = :authorId and a.board.id in :boardIds "
            + "group by a.board.id")
    List<Object[]> countByAuthor(Long authorId, Collection<Long> boardIds);

    /** The member's posts on the boards given, newest first. */
    @Query("select a from Article a where a.author.id = :authorId and a.board.id in :boardIds "
            + "order by a.createdAt desc, a.id desc")
    List<Article> findByAuthor(Long authorId, Collection<Long> boardIds, Pageable page);

    /**
     * [reply id, title of the post it answers] for each of these replies: the parent is the post in the same thread
     * whose path is the reply's path less its last step ({@code ReplyPath}, two characters a step).
     */
    @Query("select r.id, p.title from Article r, Article p where r.id in :ids and p.threadNo = r.threadNo "
            + "and r.replyPath <> '' and p.replyPath = substring(r.replyPath, 1, length(r.replyPath) - 2)")
    List<Object[]> parentTitles(@Param("ids") Collection<Long> ids);
}
