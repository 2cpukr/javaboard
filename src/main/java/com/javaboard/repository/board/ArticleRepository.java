package com.javaboard.repository.board;

import org.springframework.data.domain.Limit;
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

    /**
     * A visitor's posts on the board that carry this contact (a 상담 문의's {@code extra_2}), newest first (ids only):
     * {@code contact} is a phone number's digits ({@code phone}) or an email in lower case ({@code GuestContact}).
     */
    @Query("select a.id from Article a where a.board.id = :boardId and a.author is null "
            + "and ((:phone = true and replace(a.extras.text2, '-', '') = :contact) "
            + "or (:phone = false and lower(a.extras.text2) = :contact)) order by a.id desc")
    List<Long> findVisitorPostIds(@Param("boardId") Long boardId, @Param("contact") String contact,
                                  @Param("phone") boolean phone, Pageable page);

    /** Which of these posts still exist (ids only). */
    default List<Long> findExistingIds(Collection<Long> ids) {
        return ids.isEmpty() ? List.of() : findIdsIn(ids);
    }

    @Query("select a.id from Article a where a.id in :ids")
    List<Long> findIdsIn(@Param("ids") Collection<Long> ids);


    /** How the text of each of these posts of the board begins, {@code length} characters at most. */
    @Query("select new com.javaboard.repository.board.PostOpening(a.id, substring(a.content, 1, :length), a.createdAt) from Article a "
            + "where a.board.id = :boardId and a.id in :ids")
    List<PostOpening> openings(Long boardId, Collection<Long> ids, int length);

    boolean existsByBoard_Id(Long boardId);

    /**
     * The board's 상담 문의 written before this time, oldest first: only posts whose {@code extra_3} starts with the
     * consent record ({@code GuestInquiryBoardSkin.CONSENT}), so ordinary posts of a board changed to that skin stay.
     */
    @Query("select a from Article a where a.board = :board and a.createdAt < :before "
            + "and a.extras.text3 like concat(:consent, '%') order by a.id")
    List<Article> findInquiriesBefore(Board board, Instant before, String consent, Pageable limit);

    // A thread stays on one board, and a post is changed on its board: these take the board (the partition key) so
    // PostgreSQL looks in that board's partition only, not in every board's.

    /** The posts of one thread at or below {@code path} other than {@code id} (its replies, at any depth). */
    boolean existsByBoard_IdAndThreadNoAndReplyPathStartingWithAndIdNot(Long boardId, Long threadNo, String path, Long id);

    @Query("select a.replyPath from Article a where a.board.id = :boardId and a.threadNo = :threadNo")
    List<String> findReplyPaths(Long boardId, Long threadNo);

    /** The thread's first post, locked so replies to the same thread pick their paths one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.board.id = :boardId and a.threadNo = :threadNo and a.replyPath = ''")
    Optional<Article> lockThread(Long boardId, Long threadNo);

    @Query("select a.viewCount from Article a where a.id = :id")
    Optional<Integer> findViewCount(Long id);

    /** The category of the first post of a thread. */
    @Query("select a.categoryId from Article a where a.board.id = :boardId and a.threadNo = :threadNo "
            + "and a.replyPath = com.javaboard.domain.board.ReplyPath.ROOT")
    Optional<Long> findThreadCategory(Long boardId, Long threadNo);

    /** Leaves the board's posts of these categories without one, before the categories are deleted; not an edit. */
    @Modifying
    @Query("update Article a set a.categoryId = null where a.board.id = :boardId and a.categoryId in :categoryIds")
    int clearCategories(Long boardId, Collection<Long> categoryIds);

    /** Files the replies of a thread under the category its first post was moved to; not an edit of theirs. */
    @Modifying
    @Query("update Article a set a.categoryId = :categoryId where a.board.id = :boardId and a.threadNo = :threadNo "
            + "and a.replyPath <> com.javaboard.domain.board.ReplyPath.ROOT")
    int changeRepliesCategory(Long boardId, Long threadNo, Long categoryId);

    @Modifying
    @Query("update Article a set a.viewCount = a.viewCount + :count where a.id = :id")
    int addViews(Long id, int count);

    /** {@link #addViews} with the post's board (partition key): PostgreSQL then looks in that board's partition only. */
    @Modifying
    @Query("update Article a set a.viewCount = a.viewCount + :count where a.board.id = :boardId and a.id = :id")
    int addViewsOnBoard(Long boardId, Long id, int count);

    /**
     * The post with this id on this board. With the board (partition key) PostgreSQL looks in that board's partition
     * only; by id alone it looked up the id in every board's partition.
     */
    @Query("select a from Article a where a.board.id = :boardId and a.id = :id")
    Optional<Article> findOnBoard(Long boardId, Long id);

    /**
     * {@link #findOnBoard} locked until the transaction ends: a move copies the post's comments and then deletes it,
     * so a comment being written meanwhile waits and then finds the post gone instead of being deleted uncopied.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.board.id = :boardId and a.id = :id")
    Optional<Article> lockOnBoard(Long boardId, Long id);

    /** Adds {@code delta} to the post's comment count (a comment written: 1, deleted: -1). */
    @Modifying(flushAutomatically = true)
    @Query("update Article a set a.commentCount = a.commentCount + :delta where a.board.id = :boardId and a.id = :id")
    void addComments(Long boardId, Long id, int delta);

    /** Counts the post's comments that are not deleted again, the site's own aside (a post just copied with its comments). */
    @Modifying(flushAutomatically = true)
    @Query("update Article a set a.commentCount = (select count(c) from ArticleComment c where c.boardId = :boardId "
            + "and c.article.id = :id and c.deleted = false and c.siteWriter is null) where a.board.id = :boardId and a.id = :id")
    void recountComments(Long boardId, Long id);

    /** Whether the post has a reply (at any depth) by someone else than its author. */
    @Query("select count(r) > 0 from Article r where r.board.id = :boardId and r.threadNo = :threadNo and r.id <> :id "
            + "and r.replyPath like concat(:path, '%') and (r.author is null or r.author.id <> :memberId)")
    boolean hasRepliesByOthers(Long boardId, Long threadNo, String path, Long id, Long memberId);

    /** Makes a post secret or not without touching its change time (not an edit); {@code shared}: for who commented on it too. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.secret = :secret, a.secretShared = :shared where a.board.id = :boardId and a.id = :id")
    void markSecret(Long boardId, Long id, boolean secret, boolean shared);

    /** Closes a post's comments or opens them ({@code null}) without touching its change time (not an edit). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.commentsClosed = :closed where a.board.id = :boardId and a.id = :id")
    void closeComments(Long boardId, Long id, com.javaboard.domain.board.CommentsClosed closed);

    /**
     * Keeps up to which comment a question needs no answer ({@code AskedAgain.SETTLED}; {@code null} for none) without
     * touching its change time (a board manager's step, not an edit).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.extras.number2 = :commentId where a.board.id = :boardId and a.id = :id")
    void markSettled(Long boardId, Long id, Long commentId);

    /** Makes a first post a notice or not without touching its change time (a board manager's step, not an edit). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.notice = :notice where a.board.id = :boardId and a.id = :id")
    void markNotice(Long boardId, Long id, boolean notice);

    /**
     * Makes a first post a group or site-wide notice for a period, or neither ({@code scope} null), without touching
     * its change time.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.noticeScope = :scope, a.noticeStartsAt = :startsAt, a.noticeEndsAt = :endsAt, "
            + "a.noticeById = :byId where a.board.id = :boardId and a.id = :id")
    void markWideNotice(Long boardId, Long id, com.javaboard.domain.board.NoticeScope scope, java.time.Instant startsAt,
                        java.time.Instant endsAt, Long byId);

    /** The board's posts that are notices of {@code scope} (whatever their period): only their ids and periods. */
    @Query("select new com.javaboard.dto.board.WideNoticePeriod(a.id, a.noticeStartsAt, a.noticeEndsAt) from Article a "
            + "where a.board.id = :boardId and a.noticeScope = :scope")
    java.util.List<com.javaboard.dto.board.WideNoticePeriod> wideNotices(Long boardId, com.javaboard.domain.board.NoticeScope scope);

    /** Adds to a post's recommend ({@code up}) and not-recommend ({@code down}) counts (negative to take away). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Article a set a.recommendCount = a.recommendCount + :up, "
            + "a.disrecommendCount = a.disrecommendCount + :down where a.board.id = :boardId and a.id = :id")
    void addVotes(Long boardId, Long id, int up, int down);

    long countByBoard(Board board);

    /**
     * [reply id, title, board id and author id of the post it answers] for each of these replies: the parent is the post in the same thread
     * whose path is the reply's path less its last step ({@code ReplyPath}, two characters a step).
     */
    @Query("select r.id, p.title, p.board.id, p.author.id from Article r, Article p where r.id in :ids and p.threadNo = r.threadNo "
            + "and r.replyPath <> '' and p.replyPath = substring(r.replyPath, 1, length(r.replyPath) - 2)")
    List<Object[]> parentTitles(@Param("ids") Collection<Long> ids);

    /** [id, title, board id, author id] of each of these posts that still exists. */
    @Query("select a.id, a.title, a.board.id, a.author.id from Article a where a.id in :ids")
    List<Object[]> titles(@Param("ids") Collection<Long> ids);

    /** Posts written since {@code since} (the admin dashboard's summary; {@code idx_articles_created}). */
    @Query("select count(a) from Article a where a.createdAt >= :since")
    long countWrittenSince(@Param("since") Instant since);

    /** Posts below an id, newest first, with their titles as the text, for the administrator's word search. */
    @Query("select new com.javaboard.repository.board.PostText(a.id, a.title, a.id, a.title, "
            + "b.code, b.name, a.createdAt, b.id, a.secret, b.listScope) from Article a join a.board b "
            + "where a.id < :before order by a.id desc")
    List<PostText> findTitlesBefore(@Param("before") Long before, Limit limit);

    /** Posts below an id, newest first, with their plain text, for the administrator's word search. */
    @Query("select new com.javaboard.repository.board.PostText(a.id, a.content, a.id, a.title, "
            + "b.code, b.name, a.createdAt, b.id, a.secret, b.listScope) from Article a join a.board b "
            + "where a.id < :before order by a.id desc")
    List<PostText> findTextsBefore(@Param("before") Long before, Limit limit);

    /** Posts with a skin's extra text (V44) below an id, newest first, those texts together, for the administrator's word search. */
    @Query("select new com.javaboard.repository.board.PostText(a.id, concat(coalesce(a.extras.text1, ''), ' ', "
            + "coalesce(a.extras.text2, ''), ' ', coalesce(a.extras.text3, ''), ' ', coalesce(a.extras.text4, ''), ' ', "
            + "coalesce(a.extras.text5, '')), a.id, a.title, b.code, b.name, a.createdAt, b.id, a.secret, b.listScope) "
            + "from Article a join a.board b "
            + "where a.id < :before and (a.extras.text1 is not null or a.extras.text2 is not null "
            + "or a.extras.text3 is not null or a.extras.text4 is not null or a.extras.text5 is not null) order by a.id desc")
    List<PostText> findExtrasBefore(@Param("before") Long before, Limit limit);

    /** The first characters of a post's text. */
    record Opening(Long id, String opening) {
    }

    /** The start of these posts' text (at most 300 characters each), for short lists that show a line or two of it. */
    @Query("select new com.javaboard.repository.board.ArticleRepository$Opening(a.id, substring(a.content, 1, 300)) "
            + "from Article a where a.board.id = :boardId and a.id in :ids")
    List<Opening> findOpenings(Long boardId, Collection<Long> ids);
}
