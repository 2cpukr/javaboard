package com.javaboard.repository.board;

import com.javaboard.dto.common.SearchWords;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * A member's scraps whose post title has every word ({@code /my/scraps?q=}): counts per board and one page, newest
 * scrap first. Only that member's scrap rows are looked at (index {@code (user_id, ...)}), joined to their posts on the
 * post's id and board (partition key), so the title match runs over a few hundred rows at most. Without words the count
 * reads the scrap rows alone.
 */
@Repository
public class ArticleScrapSearch {

    private static final String JOIN = " from ArticleScrap s join ArticleSummary a on a.id = s.articleId and a.board.id = s.boardId";
    private static final String MINE = " where s.userId = :userId and s.boardId in :boardIds";

    private final EntityManager entityManager;

    public ArticleScrapSearch(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Board id and how many of the member's scraps on it match, among {@code boardIds}. */
    public List<Object[]> countByBoard(Long userId, Collection<Long> boardIds, SearchWords words) {
        var from = words.isEmpty() ? " from ArticleScrap s" : JOIN;
        var query = entityManager.createQuery("select s.boardId, count(s)" + from + MINE + titleHas(words)
                + " group by s.boardId", Object[].class);
        return bind(query, userId, boardIds, words).getResultList();
    }

    /** One page of the matching scraps with their posts: {@code [ArticleScrap, ArticleSummary]} (without the posts' text). */
    public List<Object[]> find(Long userId, Collection<Long> boardIds, SearchWords words, Pageable pageable) {
        var query = entityManager.createQuery("select s, a" + JOIN + MINE + titleHas(words)
                + " order by s.createdAt desc, s.id desc", Object[].class);
        return bind(query, userId, boardIds, words)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();
    }

    private static String titleHas(SearchWords words) {
        var condition = new StringBuilder();
        for (int i = 0; i < words.words().size(); i++) {
            condition.append(" and lower(a.title) like :word").append(i).append(" escape '\\'");
        }
        return condition.toString();
    }

    private static <T> TypedQuery<T> bind(TypedQuery<T> query, Long userId, Collection<Long> boardIds, SearchWords words) {
        query.setParameter("userId", userId).setParameter("boardIds", boardIds);
        for (int i = 0; i < words.words().size(); i++) {
            query.setParameter("word" + i, SearchWords.likePattern(words.words().get(i)));
        }
        return query;
    }
}
