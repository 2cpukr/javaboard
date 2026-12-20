package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import com.javaboard.dto.common.SearchWords;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Expression;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Site search queries over posts of several boards (standard criteria queries, no database-specific SQL): a page in
 * relevance order (each word in the title counts {@value #TITLE_WEIGHT}, in the content {@value #CONTENT_WEIGHT}, then
 * newest) or newest first, and the number of results per board (all of them, or one board at a time up to a limit).
 */
@Repository
public class ArticleSearchRepository {

    static final int TITLE_WEIGHT = 3;
    static final int CONTENT_WEIGHT = 1;

    private final EntityManager entityManager;

    public ArticleSearchRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public List<Article> find(Specification<Article> where, SearchWords words, boolean byRelevance, int offset, int limit) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Article.class);
        var root = query.from(Article.class);
        query.select(root).where(where.toPredicate(root, query, cb));
        var newest = List.of(cb.desc(root.get("createdAt")), cb.desc(root.get("id")));
        if (byRelevance && !words.isEmpty()) {
            Expression<Integer> score = cb.literal(0);
            for (var word : words.words()) {
                var pattern = SearchWords.likePattern(word);
                score = cb.sum(score, cb.<Integer>selectCase()
                        .when(cb.like(cb.lower(root.get("title")), pattern, '\\'), TITLE_WEIGHT).otherwise(0));
                score = cb.sum(score, cb.<Integer>selectCase()
                        .when(cb.like(cb.lower(root.get("content")), pattern, '\\'), CONTENT_WEIGHT).otherwise(0));
            }
            query.orderBy(cb.desc(score), newest.get(0), newest.get(1));
        } else {
            query.orderBy(newest);
        }
        return entityManager.createQuery(query).setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    /** The posts with these ids, in the order of the ids (one that no longer exists is left out). */
    public List<Article> findAllInOrder(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        var byId = new HashMap<Long, Article>();
        entityManager.createQuery("select a from Article a join fetch a.board where a.id in :ids", Article.class)
                .setParameter("ids", ids).getResultList().forEach(article -> byId.put(article.getId(), article));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Board id → number of posts matching. */
    public Map<Long, Long> countByBoard(Specification<Article> where) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var root = query.from(Article.class);
        var board = root.get("board").<Long>get("id");
        var count = cb.count(root);
        query.select(cb.tuple(board, count)).where(where.toPredicate(root, query, cb)).groupBy(board);
        var counts = new HashMap<Long, Long>();
        for (var row : entityManager.createQuery(query).getResultList()) {
            counts.put(row.get(board), row.get(count));
        }
        return counts;
    }

    /**
     * How many posts match, counting only up to {@code limit + 1} (their ids), so a count above {@code limit} means
     * "more than that" and a common word does not read all its matches.
     */
    public long countUpTo(Specification<Article> where, int limit) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var root = query.from(Article.class);
        query.select(root.get("id")).where(where.toPredicate(root, query, cb));
        return entityManager.createQuery(query).setMaxResults(limit + 1).getResultList().size();
    }
}
