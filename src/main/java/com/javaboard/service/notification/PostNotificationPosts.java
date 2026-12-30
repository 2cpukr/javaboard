package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.repository.board.ArticleRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** The post itself (a new question, a post whose poll closed, one put in a site collection or taken down), for the notifications page. */
@Component
class PostNotificationPosts implements NotificationPosts {

    private final ArticleRepository articles;

    PostNotificationPosts(ArticleRepository articles) {
        this.articles = articles;
    }

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.INQUIRY, NotificationType.POLL_CLOSED,
                NotificationType.COLLECTION_PICKED, NotificationType.COLLECTION_TAKEDOWN, NotificationType.TRADE_CLOSED,
                NotificationType.AI_WRITE, NotificationType.POST_CLOSED, NotificationType.POST_REOPENED);
    }

    @Override
    public Map<Long, Post> posts(Collection<Long> articleIds) {
        return NotificationPosts.byTarget(articles.titles(articleIds));
    }
}
