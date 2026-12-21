package com.javaboard.service.board;

import java.util.Collection;
import java.util.List;

/**
 * Posts' views or votes changed, published in that transaction (e.g. popular posts check the posts once it commits).
 * Views are written for many posts at once ({@link ArticleViews}), so one event names them all.
 */
public record ArticleCountedEvent(Collection<Long> articleIds) {

    public ArticleCountedEvent {
        articleIds = List.copyOf(articleIds);
    }

    public ArticleCountedEvent(Long articleId) {
        this(List.of(articleId));
    }
}
