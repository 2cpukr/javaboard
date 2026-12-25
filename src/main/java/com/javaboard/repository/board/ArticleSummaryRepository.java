package com.javaboard.repository.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ArticleSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Posts as lists read them ({@link ArticleSummary}, without their text): a board's list and notices, the newest posts
 * of a board, a member's posts and the posts before and after one. Searches that look at the text match on
 * {@code Article} and list the matching ids here ({@code MatchingIds}).
 */
public interface ArticleSummaryRepository extends JpaRepository<ArticleSummary, Long>, JpaSpecificationExecutor<ArticleSummary> {

    /** How many of the board's list posts (not notices) come up to this place in the list order, itself included. */
    @Query("select count(a) from ArticleSummary a where a.board.id = :boardId and a.notice = false and "
            + "(a.threadNo < :threadNo or (a.threadNo = :threadNo and a.replyPath <= :replyPath))")
    long countListedUpTo(@Param("boardId") Long boardId, @Param("threadNo") Long threadNo,
                         @Param("replyPath") String replyPath);

    /** The post's summary on its board (partition), e.g. to check who may see it without reading its text. */
    @Query("select a from ArticleSummary a where a.board.id = :boardId and a.id = :id")
    Optional<ArticleSummary> findOnBoard(@Param("boardId") Long boardId, @Param("id") Long id);

    /** The highest post number in use on any board; none without posts. */
    @Query("select max(a.id) from ArticleSummary a")
    Optional<Long> findLastId();

    /** Whether this member wrote the first post of the thread. */
    @Query("select count(a) > 0 from ArticleSummary a where a.board.id = :boardId and a.threadNo = :threadNo "
            + "and a.replyPath = com.javaboard.domain.board.ReplyPath.ROOT and a.author.id = :memberId")
    boolean isThreadOf(@Param("boardId") Long boardId, @Param("threadNo") Long threadNo, @Param("memberId") Long memberId);

    List<ArticleSummary> findByBoardAndNoticeTrueOrderByThreadNoAscReplyPathAsc(Board board);

    /** The group and site-wide notices (그룹·전체 공지, any period), newest first, with their boards. */
    @Query("select a from ArticleSummary a join fetch a.board where a.noticeScope is not null order by a.id desc")
    List<ArticleSummary> findWideNotices();

    /** A page of the board's plain list (notices left out), without counting the whole list. */
    List<ArticleSummary> findByBoardAndNoticeFalse(Board board, Pageable page);

    /** A page of the posts of one category (notices left out), counted (idx_articles_category). */
    Page<ArticleSummary> findByBoardAndNoticeFalseAndCategoryId(Board board, Long categoryId, Pageable page);

    /**
     * The ids of a page of the board's plain list, in list order: read from the index alone
     * ({@code idx_articles_plain_list}), so a deep page does not read the posts it skips (BoardListPages).
     */
    @Query("select a.id from ArticleSummary a where a.board = :board and a.notice = false order by a.threadNo, a.replyPath")
    List<Long> findPlainListIds(Board board, Pageable page);

    /** The posts with these ids, in no particular order. */
    @Query("select a from ArticleSummary a where a.id in :ids")
    List<ArticleSummary> findByIds(Collection<Long> ids);

    /** {@link #findByIds} on one board (partition), with the board. */
    @Query("select a from ArticleSummary a join fetch a.board where a.board.id = :boardId and a.id in :ids")
    List<ArticleSummary> findOnBoard(@Param("boardId") Long boardId, @Param("ids") Collection<Long> ids);

    /**
     * The newest posts of one board, with their board; none on a board that lists only one's own posts. One board at a
     * time, so PostgreSQL reads its partition's newest index entries; for several boards at once it sorted all their
     * posts (load test: 0.1~0.5 s for 300,000 posts on every home page after a new post).
     */
    @Query("select a from ArticleSummary a join fetch a.board where a.board.id = :boardId "
            + "and a.board.listScope = com.javaboard.domain.board.ListScope.ALL order by a.createdAt desc, a.id desc")
    List<ArticleSummary> findRecent(Long boardId, Pageable limit);

    /**
     * Question {@code a} waits for no answer: someone other than its author commented on it ({@code c}; anyone, on a
     * visitor's) and nobody wrote after that ({@code m}), except up to the comment a manager marked as needing none
     * ({@code AskedAgain.SETTLED}). Deleted comments and the site's notes are no words. The question is named once more
     * beside its comment ({@code q}): PostgreSQL then joins the tables instead of looking up every comment.
     */
    String ANSWERED = " exists (select c.id from ArticleComment c join ArticleSummary q on q.id = c.article.id and q.board.id = c.boardId "
            + "where c.boardId = :boardId and c.article.id = a.id and c.deleted = false and c.note = false "
            + "and (c.author is null or q.author is null or c.author.id <> q.author.id)";
    String LAST = " and not exists (select m.id from ArticleComment m where m.boardId = :boardId and m.article.id = c.article.id "
            + "and m.deleted = false and m.note = false and m.id > c.id and (q.extras.number2 is null or m.id > q.extras.number2)";
    String UNANSWERED = " from ArticleSummary a where a.board.id = :boardId and a.notice = false and not" + ANSWERED + LAST + "))";

    /**
     * The board's questions (posts, not notices) waiting for an answer: never answered, or asked again since the last
     * answer; newest first.
     */
    @Query(value = "select a" + UNANSWERED + " order by a.id desc", countQuery = "select count(a)" + UNANSWERED)
    Page<ArticleSummary> findUnanswered(@Param("boardId") Long boardId, Pageable pageable);

    @Query("select count(a)" + UNANSWERED)
    long countUnanswered(@Param("boardId") Long boardId);

    /** Of these questions, those that wait for no answer ({@link #findUnanswered} has the others). */
    default Set<Long> answered(Long boardId, Collection<Long> ids) {
        return ids.isEmpty() ? Set.of() : Set.copyOf(findAnswered(boardId, ids));
    }

    @Query("select a.id from ArticleSummary a where a.board.id = :boardId and a.id in :ids and" + ANSWERED + LAST + "))")
    List<Long> findAnswered(Long boardId, Collection<Long> ids);

    /** Whether the question waits for no answer when one comment is left out: before it was written, or once it is deleted. */
    @Query("select count(a) > 0 from ArticleSummary a where a.board.id = :boardId and a.id = :id and" + ANSWERED
            + " and c.id <> :commentId" + LAST + " and m.id <> :commentId))")
    boolean isAnsweredWithout(Long boardId, Long id, Long commentId);

    /** The comment its author asked the question again with: their own, the last word on it, after someone else's. */
    @Query("select c.id from ArticleComment c where c.boardId = :boardId and c.article.id = :id and c.author.id = :authorId "
            + "and c.deleted = false and c.note = false and not exists (select m.id from ArticleComment m "
            + "where m.boardId = :boardId and m.article.id = :id and m.deleted = false and m.note = false and m.id > c.id) "
            + "and exists (select o.id from ArticleComment o where o.boardId = :boardId and o.article.id = :id "
            + "and o.deleted = false and o.note = false and (o.author is null or o.author.id <> :authorId))")
    Optional<Long> findAskedAgain(Long boardId, Long id, Long authorId);

    /** Per board (of those given), how many posts the member wrote: rows of board id and count. */
    @Query("select a.board.id, count(a) from ArticleSummary a where a.author.id = :authorId and a.board.id in :boardIds "
            + "group by a.board.id")
    List<Object[]> countByAuthor(Long authorId, Collection<Long> boardIds);

    /** The member's posts on the boards given, newest first. */
    @Query("select a from ArticleSummary a where a.author.id = :authorId and a.board.id in :boardIds "
            + "order by a.createdAt desc, a.id desc")
    List<ArticleSummary> findByAuthor(Long authorId, Collection<Long> boardIds, Pageable page);

    /**
     * The post right after this one in the board's list order (older thread, or the next reply). The extra
     * {@code threadNo >=} bound lets the list index start at this post; with only the {@code or} PostgreSQL read the
     * board's whole index from the other end (load test: 0.14 s for a board of 100,000 posts, on every post page).
     */
    @Query("select a from ArticleSummary a where a.board = :board and a.threadNo >= :threadNo and (a.threadNo > :threadNo "
            + "or (a.threadNo = :threadNo and a.replyPath > :replyPath)) order by a.threadNo, a.replyPath")
    List<ArticleSummary> findAfter(Board board, Long threadNo, String replyPath, Pageable limit);

    /** The post right before this one in the board's list order (bounded like {@link #findAfter}). */
    @Query("select a from ArticleSummary a where a.board = :board and a.threadNo <= :threadNo and (a.threadNo < :threadNo "
            + "or (a.threadNo = :threadNo and a.replyPath < :replyPath)) order by a.threadNo desc, a.replyPath desc")
    List<ArticleSummary> findBefore(Board board, Long threadNo, String replyPath, Pageable limit);
}
