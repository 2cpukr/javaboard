package com.javaboard.repository.board;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Posts and comments written with an AI app ({@code mcp_client_id}, V159), newest first, for administrators. Every
 * query says {@code mcp_client_id is not null}, which on PostgreSQL reads the small indexes of just those rows (V161).
 * A post is listed without its text.
 */
@Repository
public class AiWrittenSearch {

    /** Only what is asked for; {@code null} leaves that open. {@code until} and {@code below} (an id) are not included. */
    public record Wanted(Collection<Long> boards, Collection<Long> apps, Collection<Long> authors, Instant since,
                         Instant until, Collection<Long> ids, Long below) {
    }

    /** A post ({@code text} null), or a comment with its text and the post it is on. */
    public record Found(Long id, Long articleId, Long boardId, String title, String text, Boolean secret, Integer comments,
                        Long authorId, Long app, Instant writtenAt) {
    }

    private static final String ROW = "select new com.javaboard.repository.board.AiWrittenSearch$Found(";
    private static final String POST = ROW + "w.id, w.id, w.board.id, w.title, cast(null as string), w.secret, "
            + "w.commentCount, w.author.id, w.mcpClientId, w.createdAt)";
    private static final String POSTS = " from Article w where w.mcpClientId is not null and w.board.id in :boards";
    private static final String COMMENT = ROW + "w.id, a.id, w.boardId, a.title, w.content, w.secret, 0, w.author.id, "
            + "w.mcpClientId, w.createdAt)";
    private static final String COMMENTS = " from ArticleComment w join ArticleSummary a on a.id = w.article.id "
            + "and a.board.id = w.boardId where w.mcpClientId is not null and w.deleted = false and w.boardId in :boards";

    private final EntityManager entityManager;

    public AiWrittenSearch(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Page<Found> posts(Wanted wanted, Pageable pageable) {
        return page(POST, POSTS, wanted, pageable);
    }

    public Page<Found> comments(Wanted wanted, Pageable pageable) {
        return page(COMMENT, COMMENTS, wanted, pageable);
    }

    private Page<Found> page(String select, String from, Wanted wanted, Pageable pageable) {
        if (wanted.boards().isEmpty()) {
            return Page.empty(pageable);
        }
        var values = new LinkedHashMap<String, Object>();
        values.put("boards", wanted.boards());
        var where = from + and(" and w.mcpClientId in :apps", "apps", wanted.apps(), values)
                + and(" and w.author.id in :authors", "authors", wanted.authors(), values)
                + and(" and w.createdAt >= :since", "since", wanted.since(), values)
                + and(" and w.createdAt < :until", "until", wanted.until(), values)
                + and(" and w.id in :ids", "ids", wanted.ids(), values)
                + and(" and w.id < :below", "below", wanted.below(), values);
        long total = bind(entityManager.createQuery("select count(w.id)" + where, Long.class), values).getSingleResult();
        if (total == 0) {
            return Page.empty(pageable);
        }
        List<Found> rows = bind(entityManager.createQuery(select + where + " order by w.id desc", Found.class), values)
                .setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize()).getResultList();
        return new PageImpl<>(rows, pageable, total);
    }

    private static String and(String condition, String name, Object value, Map<String, Object> values) {
        if (value == null) {
            return "";
        }
        values.put(name, value);
        return condition;
    }

    private static <T> TypedQuery<T> bind(TypedQuery<T> query, Map<String, Object> values) {
        values.forEach(query::setParameter);
        return query;
    }
}
