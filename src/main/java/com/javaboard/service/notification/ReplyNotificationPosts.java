package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.repository.board.ArticleRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** The post a reply post answers (the member's own post), for the notifications page. */
@Component
class ReplyNotificationPosts implements NotificationPosts {

    private final ArticleRepository articles;

    ReplyNotificationPosts(ArticleRepository articles) {
        this.articles = articles;
    }

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.ARTICLE_REPLY);
    }

    @Override
    public Map<Long, String> titles(Collection<Long> replyIds) {
        return NotificationPosts.byTarget(articles.parentTitles(replyIds));
    }
}
