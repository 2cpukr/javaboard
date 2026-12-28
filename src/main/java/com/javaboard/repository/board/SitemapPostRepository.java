package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The posts of the sitemap: a range of post numbers read by the primary key, so a range takes the same time however many
 * posts the site has, and only the three columns the sitemap writes.
 */
@Repository
public class SitemapPostRepository {

    /** A post's number, board and last change. */
    public record SitemapPost(Long id, Long boardId, Instant updatedAt) {
    }

    /** Boards whose posts are left out unless they match {@code open} ({@code null}: every post that is not secret). */
    public record OpenOn(Collection<Long> boardIds, Specification<Article> open) {
    }

    private final EntityManager entityManager;

    public SitemapPostRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** The posts numbered from {@code from} up to but not including {@code to} on these boards that are not secret, by number. */
    public List<SitemapPost> findRange(long from, long to, List<OpenOn> boards) {
        if (boards.isEmpty()) {
            return List.of();
        }
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(SitemapPost.class);
        var post = query.from(Article.class);
        var boardId = post.get("board").<Long>get("id");
        var id = post.<Long>get("id");
        var open = new ArrayList<Predicate>();
        for (var some : boards) {
            var on = boardId.in(some.boardIds());
            open.add(some.open() == null ? on : cb.and(on, some.open().toPredicate(post, query, cb)));
        }
        query.select(cb.construct(SitemapPost.class, id, boardId, post.get("updatedAt")))
                .where(cb.greaterThanOrEqualTo(id, from), cb.lessThan(id, to), cb.isFalse(post.get("secret")),
                        cb.or(open.toArray(Predicate[]::new)))
                .orderBy(cb.asc(id));
        return entityManager.createQuery(query).getResultList();
    }
}
