package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.repository.common.TextMatch;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.List;

/**
 * Where a post search looks (board search and site search): title, content and the post's comments that are not
 * deleted. Author searches are by nickname and handled by the caller. Secret posts and comments count only for who sees
 * them ({@code SecretAccess}) ({@code viewerId} null for a visitor or an administrator account, {@code moderator} true for
 * administrators and board managers).
 * <p>
 * A search that includes comments asks for the ids of posts with the word in their title or content <em>union</em> the
 * ids of posts with a comment that has it, each part limited to the searched boards. Each part then uses its own
 * trigram indexes on PostgreSQL; an {@code OR} with a comment subquery made PostgreSQL read every post of the boards
 * instead (load test: 9 s → 0.4 s for 300,000 posts and 1.8 million comments).
 */
public final class ArticleTextMatch {

    private ArticleTextMatch() {
    }

    /**
     * Every word in the field's places, on the given boards; {@link ArticleSearch.Field#AUTHOR} is not a text match.
     * The caller still limits the posts to those boards. Posts with one of the {@code hidden} words are left out
     * ({@link #noneOf}): their text is read only for posts found by the search, not for every post of the boards.
     */
    public static Specification<Article> of(ArticleSearch.Field field, SearchWords words, Long viewerId, boolean moderator,
                                            Collection<Long> boardIds, Collection<String> hidden) {
        List<TextMatch.Place<Article>> places = switch (field) {
            case ALL -> List.of(postOrComment(boardIds, viewerId, moderator, hidden));
            case TITLE_CONTENT -> List.of(TextMatch.attribute("title"), TextMatch.attribute("content"));
            case TITLE -> List.of(TextMatch.attribute("title"));
            case CONTENT -> List.of(TextMatch.attribute("content"));
            case COMMENT -> List.of(comments(boardIds, viewerId, moderator, hidden));
            case AUTHOR -> throw new IllegalArgumentException("Author searches look up the nickname");
        };
        var found = TextMatch.everyWord(words, places);
        // A search that includes comments leaves them out where it looks (below).
        return field == ArticleSearch.Field.ALL || field == ArticleSearch.Field.COMMENT ? found : found.and(noneOf(hidden));
    }

    /**
     * The same posts as {@link #of} without the hidden words, found by reading each post (and its comments) instead of
     * by the text indexes: for posts already narrowed down some other way, such as the newest ones.
     */
    public static Specification<Article> reading(ArticleSearch.Field field, SearchWords words, Long viewerId, boolean moderator) {
        List<TextMatch.Place<Article>> places = switch (field) {
            case ALL -> List.of(readIn("title", "content"), readInComments(viewerId, moderator));
            case TITLE_CONTENT -> List.of(readIn("title", "content"));
            case TITLE -> List.of(readIn("title"));
            case CONTENT -> List.of(readIn("content"));
            case COMMENT -> List.of(readInComments(viewerId, moderator));
            case AUTHOR -> throw new IllegalArgumentException("Author searches look up the nickname");
        };
        return TextMatch.everyWord(words, places);
    }

    private static TextMatch.Place<Article> readIn(String... attributes) {
        return (root, query, cb, pattern) -> cb.like(TextMatch.readText(root, cb, attributes), pattern, '\\');
    }

    /** Counted, so PostgreSQL reads the comments of the post at hand; an {@code EXISTS} let it read every comment with the word first. */
    private static TextMatch.Place<Article> readInComments(Long viewerId, boolean moderator) {
        return (root, query, cb, pattern) -> {
            var count = query.subquery(Long.class);
            var comment = count.from(ArticleComment.class);
            count.select(cb.count(comment)).where(cb.equal(comment.get("article").get("id"), root.get("id")),
                    cb.equal(comment.get("boardId"), root.get("board").get("id")), cb.isFalse(comment.get("deleted")),
                    visible(cb, comment, viewerId, moderator),
                    cb.like(TextMatch.readText(comment, cb, "content"), pattern, '\\'));
            return cb.greaterThan(count, 0L);
        };
    }

    /**
     * Posts the viewer may see: not secret and on a board that lists every post ({@code sharedBoardIds}, not one that
     * lists only one's own), or their own, or every post for a moderator.
     */
    public static Specification<Article> visibleTo(Long viewerId, boolean moderator, Collection<Long> sharedBoardIds) {
        return (root, query, cb) -> {
            if (moderator) {
                return cb.conjunction();
            }
            Predicate shared = sharedBoardIds.isEmpty() ? cb.disjunction() : root.get("board").get("id").in(sharedBoardIds);
            Predicate open = cb.and(cb.isFalse(root.get("secret")), shared);
            return viewerId == null ? open : cb.or(open, cb.equal(root.get("author").get("id"), viewerId));
        };
    }

    /**
     * Posts with none of the words in their title or content (lower case, anywhere in the text): the search-hidden words
     * that keep posts out of search results. No words, every post.
     */
    public static Specification<Article> noneOf(Collection<String> words) {
        return (root, query, cb) -> without(words, root, cb);
    }

    private static Predicate without(Collection<String> words, Path<Article> post, CriteriaBuilder cb) {
        return TextMatch.noneOf(words, post, cb, "title", "content");
    }

    /** The post's title or content has the word, or one of its comments does; and the post has no hidden word. */
    private static TextMatch.Place<Article> postOrComment(Collection<Long> boardIds, Long viewerId, boolean moderator,
                                                          Collection<String> hidden) {
        return (root, query, cb, pattern) -> {
            var inPost = query.subquery(Long.class);
            var post = inPost.from(Article.class);
            inPost.select(post.get("id")).where(post.get("board").get("id").in(boardIds),
                    cb.or(cb.like(cb.lower(post.get("title")), pattern, '\\'),
                            cb.like(cb.lower(post.get("content")), pattern, '\\')), without(hidden, post, cb));
            var inComment = commentedPosts(query, cb, pattern, boardIds, viewerId, moderator, hidden);
            return root.get("id").in(((HibernateCriteriaBuilder) cb).union(inPost, inComment));
        };
    }

    /** A comment of the post that is not deleted and the viewer may see has the word. */
    private static TextMatch.Place<Article> comments(Collection<Long> boardIds, Long viewerId, boolean moderator,
                                                     Collection<String> hidden) {
        return (root, query, cb, pattern) ->
                root.get("id").in(commentedPosts(query, cb, pattern, boardIds, viewerId, moderator, hidden));
    }

    private static Subquery<Long> commentedPosts(CriteriaQuery<?> query, CriteriaBuilder cb, String pattern,
                                                 Collection<Long> boardIds, Long viewerId, boolean moderator,
                                                 Collection<String> hidden) {
        var sub = query.subquery(Long.class);
        var comment = sub.from(ArticleComment.class);
        // On boards' partitions only (board_id), so PostgreSQL reads just those.
        sub.select(comment.get("article").get("id")).where(comment.get("boardId").in(boardIds),
                cb.isFalse(comment.get("deleted")), visible(cb, comment, viewerId, moderator),
                cb.like(cb.lower(comment.get("content")), pattern, '\\'), onPostWithout(hidden, sub, comment, cb));
        return sub;
    }

    /**
     * The comment's post has none of the words. A count, which PostgreSQL works out for each comment found; a join or
     * {@code EXISTS} let it read the text of every post of the board first.
     */
    private static Predicate onPostWithout(Collection<String> words, Subquery<Long> query, Path<ArticleComment> comment,
                                           CriteriaBuilder cb) {
        if (words.isEmpty()) {
            return cb.conjunction();
        }
        var clean = query.subquery(Long.class);
        var post = clean.from(Article.class);
        clean.select(cb.count(post)).where(cb.equal(post.get("id"), comment.get("article").get("id")),
                cb.equal(post.get("board").get("id"), comment.get("boardId")), without(words, post, cb));
        return cb.equal(clean, 1L);
    }

    private static Predicate visible(CriteriaBuilder cb, Path<ArticleComment> comment, Long viewerId, boolean moderator) {
        if (moderator) {
            return cb.conjunction();
        }
        Predicate open = cb.isFalse(comment.get("secret"));
        return viewerId == null ? open : cb.or(open, cb.equal(comment.get("author").get("id"), viewerId),
                cb.equal(comment.get("secretWriterId"), viewerId), cb.equal(comment.get("secretToId"), viewerId));
    }
}
