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
import java.util.Locale;

/**
 * Where a post search looks (board search and site search): title, content and the post's comments that are not
 * deleted. Author searches are by nickname and handled by the caller. Secret posts and comments count only for their
 * author and moderators ({@code viewerId} null for a visitor or an administrator account, {@code moderator} true for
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
     * The caller still limits the posts to those boards.
     */
    public static Specification<Article> of(ArticleSearch.Field field, SearchWords words, Long viewerId, boolean moderator,
                                            Collection<Long> boardIds) {
        List<TextMatch.Place<Article>> places = switch (field) {
            case ALL -> List.of(postOrComment(boardIds, viewerId, moderator));
            case TITLE_CONTENT -> List.of(TextMatch.attribute("title"), TextMatch.attribute("content"));
            case TITLE -> List.of(TextMatch.attribute("title"));
            case CONTENT -> List.of(TextMatch.attribute("content"));
            case COMMENT -> List.of(comments(boardIds, viewerId, moderator));
            case AUTHOR -> throw new IllegalArgumentException("Author searches look up the nickname");
        };
        return TextMatch.everyWord(words, places);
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
        return (root, query, cb) -> cb.and(words.stream().map(word -> SearchWords.likePattern(word.toLowerCase(Locale.ROOT)))
                .map(pattern -> cb.not(cb.or(cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("content")), pattern, '\\'))))
                .toArray(Predicate[]::new));
    }

    /** The post's title or content has the word, or one of its comments does. */
    private static TextMatch.Place<Article> postOrComment(Collection<Long> boardIds, Long viewerId, boolean moderator) {
        return (root, query, cb, pattern) -> {
            var inPost = query.subquery(Long.class);
            var post = inPost.from(Article.class);
            inPost.select(post.get("id")).where(post.get("board").get("id").in(boardIds),
                    cb.or(cb.like(cb.lower(post.get("title")), pattern, '\\'),
                            cb.like(cb.lower(post.get("content")), pattern, '\\')));
            var inComment = commentedPosts(query, cb, pattern, boardIds, viewerId, moderator);
            return root.get("id").in(((HibernateCriteriaBuilder) cb).union(inPost, inComment));
        };
    }

    /** A comment of the post that is not deleted and the viewer may see has the word. */
    private static TextMatch.Place<Article> comments(Collection<Long> boardIds, Long viewerId, boolean moderator) {
        return (root, query, cb, pattern) ->
                root.get("id").in(commentedPosts(query, cb, pattern, boardIds, viewerId, moderator));
    }

    private static Subquery<Long> commentedPosts(CriteriaQuery<?> query, CriteriaBuilder cb, String pattern,
                                                 Collection<Long> boardIds, Long viewerId, boolean moderator) {
        var sub = query.subquery(Long.class);
        var comment = sub.from(ArticleComment.class);
        // On boards' partitions only (board_id), so PostgreSQL reads just those.
        sub.select(comment.get("article").get("id")).where(comment.get("boardId").in(boardIds),
                cb.isFalse(comment.get("deleted")), visible(cb, comment, viewerId, moderator),
                cb.like(cb.lower(comment.get("content")), pattern, '\\'));
        return sub;
    }

    private static Predicate visible(CriteriaBuilder cb, Path<?> item, Long viewerId, boolean moderator) {
        if (moderator) {
            return cb.conjunction();
        }
        Predicate open = cb.isFalse(item.get("secret"));
        return viewerId == null ? open : cb.or(open, cb.equal(item.get("author").get("id"), viewerId));
    }
}
