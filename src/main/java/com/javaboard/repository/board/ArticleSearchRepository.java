package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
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
    private static final SearchWords NOT_SCORED = new SearchWords(List.of());

    private final EntityManager entityManager;

    public ArticleSearchRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Newest first. */
    public List<Article> findNewest(Specification<Article> where, int offset, int limit) {
        return findAllInOrder(ids(where, NOT_SCORED, offset, limit));
    }

    /**
     * In relevance order, the posts of {@code scope} with every word in their title, content or comments.
     * <p>
     * A post found only by a comment scores 0, so with one word every post that has it in the title or content comes
     * first: those are asked for alone, and the comments are searched only for a page that reaches past them. Several
     * words may be spread over a post and its comments, so they are always looked for in both.
     *
     * @param matching how many posts match in all, so comments are not searched when every one is already found
     *                 ({@link Long#MAX_VALUE} when not known)
     */
    public List<Article> findRelevant(Specification<Article> scope, TextPlaces text, SearchWords words, long matching,
                                      int offset, int limit) {
        if (words.words().size() != 1) {
            return findAllInOrder(ids(scope.and(text.in(ArticleSearch.Field.ALL)), words, offset, limit));
        }
        var inPosts = scope.and(text.in(ArticleSearch.Field.TITLE_CONTENT));
        var found = new ArrayList<>(ids(inPosts, words, offset, limit));
        if (found.size() < limit && offset + found.size() < matching) {
            long before = found.isEmpty() && offset > 0 ? count(inPosts) : offset + found.size();
            var onlyInComments = scope.and(text.in(ArticleSearch.Field.COMMENT)).and(ArticleTextMatch.noneOf(words.words()));
            found.addAll(ids(onlyInComments, NOT_SCORED, (int) Math.max(0, offset - before), limit - found.size()));
        }
        return findAllInOrder(found);
    }

    /** {@link ArticleTextMatch#of} for the searched words, boards and viewer, in the places of a field. */
    @FunctionalInterface
    public interface TextPlaces {

        Specification<Article> in(ArticleSearch.Field field);
    }

    /**
     * The ids of one page, ordered by the score of the words (none: not scored), then newest. Only the ids are chosen
     * here, so the text of every match is not carried through the sort; {@link #findAllInOrder} reads the page's posts.
     */
    private List<Long> ids(Specification<Article> where, SearchWords scored, int offset, int limit) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var root = query.from(Article.class);
        query.select(root.get("id")).where(where.toPredicate(root, query, cb));
        var order = new ArrayList<Order>();
        if (!scored.isEmpty()) {
            Expression<Integer> score = cb.literal(0);
            for (var word : scored.words()) {
                var pattern = SearchWords.likePattern(word);
                score = cb.sum(score, cb.<Integer>selectCase()
                        .when(cb.like(cb.lower(root.get("title")), pattern, '\\'), TITLE_WEIGHT).otherwise(0));
                score = cb.sum(score, cb.<Integer>selectCase()
                        .when(cb.like(cb.lower(root.get("content")), pattern, '\\'), CONTENT_WEIGHT).otherwise(0));
            }
            order.add(cb.desc(score));
        }
        order.add(cb.desc(root.get("createdAt")));
        order.add(cb.desc(root.get("id")));
        query.orderBy(order);
        return entityManager.createQuery(query).setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    private long count(Specification<Article> where) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var root = query.from(Article.class);
        query.select(cb.count(root)).where(where.toPredicate(root, query, cb));
        return entityManager.createQuery(query).getSingleResult();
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
