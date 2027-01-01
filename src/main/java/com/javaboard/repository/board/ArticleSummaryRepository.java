package com.javaboard.repository.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ArticleSummary;
import org.springframework.data.domain.Limit;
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

    /** How many of the board's posts come up to this place in the list order, itself included. */
    @Query("select count(a) from ArticleSummary a where a.board.id = :boardId and "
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

    /** A page of the board's plain list (notices in their place too), without counting the whole list. */
    List<ArticleSummary> findByBoard(Board board, Pageable page);

    /** A page of the posts of one category, counted (idx_articles_category). */
    Page<ArticleSummary> findByBoardAndCategoryId(Board board, Long categoryId, Pageable page);

    /**
     * The ids of a page of the board's plain list, in list order: read from the index alone
     * ({@code idx_articles_order}), so a deep page does not read the posts it skips (BoardListPages).
     */
    @Query("select a.id from ArticleSummary a where a.board = :board order by a.threadNo, a.replyPath")
    List<Long> findPlainListIds(Board board, Pageable page);

    /** The posts with these ids on one board (partition), with the board, in no particular order. */
    @Query("select a from ArticleSummary a join fetch a.board where a.board.id = :boardId and a.id in :ids")
    List<ArticleSummary> findOnBoard(@Param("boardId") Long boardId, @Param("ids") Collection<Long> ids);

    /** The posts with these ids on these boards (partitions), with their boards, in no particular order. */
    @Query("select a from ArticleSummary a join fetch a.board where a.board.id in :boardIds and a.id in :ids")
    List<ArticleSummary> findOnBoards(@Param("boardIds") Collection<Long> boardIds, @Param("ids") Collection<Long> ids);

    /**
     * The newest posts of one board, with their board, without those the AI keeps closed ({@link AiHeld}); none on a board that lists only one's own posts. One board at a
     * time, so PostgreSQL reads its partition's newest index entries; for several boards at once it sorted all their
     * posts (load test: 0.1~0.5 s for 300,000 posts on every home page after a new post).
     */
    @Query("select a from ArticleSummary a join fetch a.board where a.board.id = :boardId "
            + "and a.board.listScope = com.javaboard.domain.board.ListScope.ALL and" + AiHeld.NOT_HELD
            + "order by a.createdAt desc, a.id desc")
    List<ArticleSummary> findRecent(Long boardId, Pageable limit);

    /**
     * A page of the posts of these boards together, newest first, with their boards, without those the AI keeps closed ({@link AiHeld}). PostgreSQL merges the newest entries
     * of each board's own index (V74 {@code idx_articles_created}) and stops at the page's end, so it is for the first
     * pages only ({@code RecentPosts}): 1~3 ms up to the 1,000th of 400,000 posts on 40 boards.
     */
    @Query("select a from ArticleSummary a join fetch a.board where a.board.id in :boardIds and" + AiHeld.NOT_HELD
            + "order by a.createdAt desc, a.id desc")
    List<ArticleSummary> findNewest(Collection<Long> boardIds, Pageable page);

    /** How many posts of these boards {@link #findNewest} leaves out. */
    @Query("select count(a) from ArticleSummary a where a.board.id in :boardIds and" + AiHeld.HELD)
    long countHeld(Collection<Long> boardIds);

    /**
     * The board id of each post of these boards, in no particular order: as many as {@code most} is enough to count up to
     * it, and with fewer they are every board's whole count ({@code BoardPostCounts.together}).
     */
    @Query("select a.board.id from ArticleSummary a where a.board.id in :boardIds")
    List<Long> findBoardOfPosts(Collection<Long> boardIds, Limit most);

    /**
     * Question {@code a} waits for no answer: someone other than its author commented on it ({@code c}; anyone, on a
     * visitor's) and nobody wrote after that ({@code m}), except up to the comment a manager marked as needing none
     * ({@code AskedAgain.SETTLED}). Deleted comments and the site's notes and own comments are no words. The question is named once more
     * beside its comment ({@code q}): PostgreSQL then joins the tables instead of looking up every comment.
     */
    String ANSWERED = " exists (select c.id from ArticleComment c join ArticleSummary q on q.id = c.article.id and q.board.id = c.boardId "
            + "where c.boardId = :boardId and c.article.id = a.id and c.deleted = false and c.note = false and c.siteWriter is null "
            + "and (c.author is null or q.author is null or c.author.id <> q.author.id)";
    String LAST = " and not exists (select m.id from ArticleComment m where m.boardId = :boardId and m.article.id = c.article.id "
            + "and m.deleted = false and m.note = false and m.siteWriter is null and m.id > c.id and (q.extras.number2 is null or m.id > q.extras.number2)";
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
            + "and c.deleted = false and c.note = false and c.siteWriter is null and not exists (select m.id from ArticleComment m "
            + "where m.boardId = :boardId and m.article.id = :id and m.deleted = false and m.note = false and m.siteWriter is null and m.id > c.id) "
            + "and exists (select o.id from ArticleComment o where o.boardId = :boardId and o.article.id = :id "
            + "and o.deleted = false and o.note = false and o.siteWriter is null and (o.author is null or o.author.id <> :authorId))")
    Optional<Long> findAskedAgain(Long boardId, Long id, Long authorId);

    /** Per board (of those given), how many posts the member wrote: rows of board id and count. */
    @Query("select a.board.id, count(a) from ArticleSummary a where a.author.id = :authorId and a.board.id in :boardIds "
            + "group by a.board.id")
    List<Object[]> countByAuthor(Long authorId, Collection<Long> boardIds);

    /** Some of the member's posts that are not secret, as many as the limit says. */
    @Query("select a.id from ArticleSummary a where a.author.id = :authorId and a.secret = false")
    List<Long> findOpenIdsByAuthor(Long authorId, Limit limit);

    /**
     * The member's posts on a 중고장터 board by trade status ({@code extra_1}): rows of status and count. Not posts
     * without one (written under another skin), notices, nor unsold ones put up again as another ({@code extra_2}).
     */
    @Query("select a.extras.text1, count(a) from ArticleSummary a where a.board.id = :boardId and a.author.id = :authorId "
            + "and a.extras.text1 is not null and a.notice = false and (a.extras.text2 is null or a.extras.text1 = 'SOLD') "
            + "group by a.extras.text1")
    List<Object[]> countTrades(Long boardId, Long authorId);

    /** The trade status of a post {@link #countTrades} counts, on a board with this skin; empty for any other. */
    @Query("select a.extras.text1 from ArticleSummary a where a.board.id = :boardId and a.id = :id and a.board.skin = :skin "
            + "and a.extras.text1 is not null and a.notice = false and (a.extras.text2 is null or a.extras.text1 = 'SOLD')")
    Optional<String> findTrade(Long boardId, Long id, String skin);

    /** Of these numbers, those of posts there are. */
    @Query("select a.id from ArticleSummary a where a.id in :ids")
    List<Long> findExistingIds(Collection<Long> ids);

    /** The member's posts on the boards given, newest first. */
    @Query("select a from ArticleSummary a where a.author.id = :authorId and a.board.id in :boardIds "
            + "order by a.createdAt desc, a.id desc")
    List<ArticleSummary> findByAuthor(Long authorId, Collection<Long> boardIds, Pageable page);
}
