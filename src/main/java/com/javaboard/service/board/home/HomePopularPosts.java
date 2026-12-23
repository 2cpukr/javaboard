package com.javaboard.service.board.home;

import com.javaboard.service.board.ArticleQueryService.RecentArticle;

import java.util.Collection;
import java.util.List;

/**
 * The home page's 인기글 widget as the board module asks for it ({@link BoardHomeService}); the popular-post module
 * provides it ({@code service.popular.PopularHomeArticles}), so the board module does not import that module.
 */
public interface HomePopularPosts {

    /** The newest popular posts on the given boards (those the viewer may see), at most {@code count}. */
    List<RecentArticle> on(Collection<Long> boardIds, int count);
}
