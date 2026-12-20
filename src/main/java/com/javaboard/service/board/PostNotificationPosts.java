package com.javaboard.service.board;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.notification.NotificationPosts;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** The post itself (a new 상담 문의, a post whose poll closed), for the notifications page. */
@Component
class PostNotificationPosts implements NotificationPosts {

    private final ArticleRepository articles;

    PostNotificationPosts(ArticleRepository articles) {
        this.articles = articles;
    }

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.INQUIRY, NotificationType.POLL_CLOSED);
    }

    @Override
    public Map<Long, String> titles(Collection<Long> articleIds) {
        return NotificationPosts.byTarget(articles.titles(articleIds));
    }
}
