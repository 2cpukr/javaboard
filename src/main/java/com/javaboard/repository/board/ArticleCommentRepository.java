package com.javaboard.repository.board;

import org.springframework.data.domain.Limit;
import java.time.Instant;
import com.javaboard.domain.board.ArticleComment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Comments. Every query names the board ({@code board_id}) as well as the post or comment: on PostgreSQL the table is
 * partitioned by board, so the board lets it read one partition instead of every board's.
 */
public interface ArticleCommentRepository extends JpaRepository<ArticleComment, Long> {

    /** Which of these comments exist and are not deleted (ids only). */
    default List<Long> findLiveIds(Collection<Long> ids) {
        return ids.isEmpty() ? List.of() : findLiveIdsIn(ids);
    }

    @Query("select c.id from ArticleComment c where c.id in :ids and c.deleted = false")
    List<Long> findLiveIdsIn(@Param("ids") Collection<Long> ids);


    /** Every comment of the post, oldest first (deleted ones included). */
    @Query("select c from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId order by c.id")
    List<ArticleComment> findByArticle(Long boardId, Long articleId);

    /** A page of the post's comments that are not replies, in the page's order (by id). */
    @Query("select c from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.parent is null")
    List<ArticleComment> findThreads(Long boardId, Long articleId, Pageable page);

    /** How many comments of the post are not replies, up to and including {@code lastId}. */
    @Query("select count(c) from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.parent is null and c.id <= :lastId")
    long countThreadsUpTo(Long boardId, Long articleId, long lastId);

    /** How many comments of the post are not replies, from {@code firstId} on (newest first: up to that one). */
    @Query("select count(c) from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.parent is null and c.id >= :firstId")
    long countThreadsFrom(Long boardId, Long articleId, long firstId);

    /** The replies to these comments of the post, oldest first. */
    @Query("select c from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.parent.id in :parentIds order by c.id")
    List<ArticleComment> findReplies(Long boardId, Long articleId, Collection<Long> parentIds);

    /** Comments of the post that are not deleted, the site's own ({@code SiteCommentWriter}) aside. */
    @Query("select count(c) from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.deleted = false and c.siteWriter is null")
    long countLiveOf(Long boardId, Long articleId);

    /** {@link #countLiveOf} with the id of the last one, the site's own too. */
    @Query("select new com.javaboard.repository.board.LiveComments(count(case when c.siteWriter is null then 1 end), max(c.id)) from ArticleComment c "
            + "where c.boardId = :boardId and c.article.id = :articleId and c.deleted = false")
    LiveComments findLiveOf(Long boardId, Long articleId);

    /**
     * The comments of the post written after this one and not deleted, but for this member's own ({@code viewerId}; 0: a
     * visitor): rows of the comment each belongs to (itself, or its parent for a reply) and its id.
     */
    @Query("select coalesce(c.parent.id, c.id), c.id from ArticleComment c where c.boardId = :boardId "
            + "and c.article.id = :articleId and c.id > :after and c.deleted = false "
            + "and (c.author is null or c.author.id <> :viewerId)")
    List<Object[]> findWrittenAfter(Long boardId, Long articleId, long after, long viewerId);

    /** The comment with this id under this post of the board. */
    @Query("select c from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId and c.id = :id")
    Optional<ArticleComment> findOne(Long boardId, Long articleId, Long id);

    /** {@link #findOne} locked until the transaction ends: changes of one comment take their turns. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId and c.id = :id")
    Optional<ArticleComment> lockOne(Long boardId, Long articleId, Long id);

    @Query("select count(c) > 0 from ArticleComment c where c.boardId = :boardId and c.parent.id = :parentId")
    boolean hasReplies(Long boardId, Long parentId);

    /** How many replies of this comment are not deleted ({@code CommentReplyLimit}). */
    @Query("select count(c) from ArticleComment c where c.boardId = :boardId and c.parent.id = :parentId and c.deleted = false")
    long countLiveReplies(Long boardId, Long parentId);

    /** The members who commented on the post (not only deleted comments), in the order of their ids. */
    @Query("select distinct c.author.id from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.deleted = false and c.note = false and c.author is not null order by c.author.id")
    List<Long> findCommenters(Long boardId, Long articleId);

    /** Whether this member has commented on the post (deleted comments too). */
    @Query("select count(c) > 0 from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.author.id = :authorId")
    boolean hasCommented(Long boardId, Long articleId, Long authorId);

    /** Of these posts, those with a comment (not deleted) by someone other than the post's author (any, on a visitor's), the site's notes and own comments aside: answered. */
    @Query("select distinct c.article.id from ArticleComment c where c.boardId = :boardId "
            + "and c.article.id in :articleIds and c.deleted = false and c.note = false and c.siteWriter is null "
            + "and (c.author is null or c.article.author is null or c.author.id <> c.article.author.id)")
    List<Long> findAnswered(Long boardId, Collection<Long> articleIds);

    /** Comments on the post that are not deleted and not written by this member (purged authors count as others, the site's notes and own comments do not). */
    @Query("select count(c) from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.deleted = false and c.note = false and c.siteWriter is null and (c.author is null or c.author.id <> :memberId)")
    long countLiveByOthers(Long boardId, Long articleId, Long memberId);

    /** Replies first, then comments, so no row is removed while a reply still points at it (on any database). */
    @Modifying
    @Query("delete from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.parent is not null")
    void deleteRepliesOf(Long boardId, Long articleId);

    @Modifying
    @Query("delete from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId")
    void deleteAllOf(Long boardId, Long articleId);

    /** The post's comments let go of their photos (before the photos, then the post, are deleted). */
    @Modifying(flushAutomatically = true)
    @Query("update ArticleComment c set c.imageId = null where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.imageId is not null")
    void clearImagesOf(Long boardId, Long articleId);

    /** The photos of the post's comments. */
    @Query("select c.imageId from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId "
            + "and c.imageId is not null")
    List<Long> findImageIdsOf(Long boardId, Long articleId);

    /** The comment of the post with this photo. */
    @Query("select c from ArticleComment c where c.boardId = :boardId and c.article.id = :articleId and c.imageId = :imageId")
    java.util.Optional<ArticleComment> findWithImage(Long boardId, Long articleId, Long imageId);

    @Modifying(flushAutomatically = true)
    @Query("delete from ArticleComment c where c.boardId = :boardId and c.id = :id")
    void deleteOne(Long boardId, Long id);

    /** Per board (of those given), how many comments the member wrote (not the site's notes) that are not deleted: rows of board id and count. */
    @Query("select c.boardId, count(c) from ArticleComment c where c.author.id = :authorId and c.deleted = false "
            + "and c.note = false and c.boardId in :boardIds group by c.boardId")
    List<Object[]> countByAuthor(Long authorId, Collection<Long> boardIds);

    /** Some of the member's comments that are neither deleted nor secret, as many as the limit says; not the site's notes. */
    @Query("select c.id from ArticleComment c where c.author.id = :authorId and c.deleted = false and c.secret = false "
            + "and c.note = false and c.siteWriter is null")
    List<Long> findOpenIdsByAuthor(Long authorId, Limit limit);

    /**
     * The member's comments (not the site's notes) that are not deleted on the boards given, newest first, each with its post as lists read it
     * (without the post's text): {@code [ArticleComment, ArticleSummary]}.
     */
    @Query("select c, a from ArticleComment c join ArticleSummary a on a.id = c.article.id and a.board.id = c.boardId "
            + "where c.author.id = :authorId and c.deleted = false "
            + "and c.note = false and c.boardId in :boardIds order by c.createdAt desc, c.id desc")
    List<Object[]> findByAuthor(Long authorId, Collection<Long> boardIds, Pageable page);

    /** Makes a comment secret or not without touching its change time (not an edit). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ArticleComment c set c.secret = :secret where c.boardId = :boardId and c.id = :id")
    void markSecret(Long boardId, Long id, boolean secret);

    /** From now on seen only by its author and moderators while secret ({@code ArticleComment.shareSecret}). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ArticleComment c set c.secretWriterId = null, c.secretToId = null where c.boardId = :boardId and c.id = :id")
    void unshareSecret(Long boardId, Long id);

    /** [comment id, title, board id and author id of its post, the comment's site writer or null] for each of these comments. */
    @Query("select c.id, a.title, a.board.id, a.author.id, c.siteWriter from ArticleComment c join c.article a where c.id in :ids")
    List<Object[]> postTitles(@Param("ids") Collection<Long> ids);

    /** Comments written since {@code since}, deleted ones too (the admin dashboard's summary; {@code idx_article_comments_created}). */
    @Query("select count(c) from ArticleComment c where c.createdAt >= :since")
    long countWrittenSince(@Param("since") Instant since);

    /** Comments that are not deleted below an id, newest first, with their post and board, for the banned-word search. */
    @Query("select new com.javaboard.repository.board.PostText(c.id, c.content, a.id, a.title, b.code, b.name, c.createdAt, "
            + "b.id, case when a.secret = true or c.secret = true then true else false end, b.listScope) "
            + "from ArticleComment c join c.article a join a.board b where c.id < :before and c.deleted = false "
            + "order by c.id desc")
    List<PostText> findTextsBefore(@Param("before") Long before, Limit limit);
}
