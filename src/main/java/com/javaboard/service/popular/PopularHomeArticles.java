package com.javaboard.service.popular;

import com.javaboard.repository.popular.PopularArticleRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.board.home.HomePopularPosts;
import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

/**
 * The home page's 인기글 widget (placed with {@code popular} in home.left/right): the popular posts of every board
 * the viewer may see, newest registration first. Blocked ones and posts made a notice or secret after they became
 * popular are left out. The rows are the same for everyone (made without a viewer) and kept in memory for
 * {@code javaboard.popular.home-cache} (default 5 minutes), so a block or a change shows that late.
 */
@Component
public class PopularHomeArticles implements HomePopularPosts {

    /** How many are shown. */
    public static final int SHOWN = 10;
    /** How many are kept to fill the list once the boards the viewer may not see are left out. */
    private static final int KEPT = 50;

    private final PopularArticleRepository popular;
    private final ArticleQueryService articles;
    private final RecentCache<String, List<RecentArticle>> cache;

    public PopularHomeArticles(PopularArticleRepository popular, ArticleQueryService articles,
                               @Value("${javaboard.popular.home-cache:5m}") Duration cacheTtl) {
        this.popular = popular;
        this.articles = articles;
        this.cache = new RecentCache<>(1, cacheTtl);
    }

    /** The newest popular posts on the given boards (those the viewer may see), at most {@value #SHOWN}. */
    @Override
    @Transactional(readOnly = true)
    public List<RecentArticle> on(Collection<Long> boardIds) {
        return kept().stream().filter(post -> boardIds.contains(post.boardId())).limit(SHOWN).toList();
    }

    /** Forgets the kept list (tests, or right after a change that should show at once). */
    public void clear() {
        cache.removeIf(key -> true);
    }

    private List<RecentArticle> kept() {
        return cache.get("").orElseGet(() -> {
            var rows = List.copyOf(articles.withBoards(popular.shownOnHome(PageRequest.of(0, KEPT))));
            cache.put("", rows);
            return rows;
        });
    }
}
