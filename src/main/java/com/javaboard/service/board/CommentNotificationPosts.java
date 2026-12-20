package com.javaboard.service.board;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.service.notification.NotificationPosts;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** The post a comment or a reply to a comment was written on, for the notifications page. */
@Component
class CommentNotificationPosts implements NotificationPosts {

    private final ArticleCommentRepository comments;

    CommentNotificationPosts(ArticleCommentRepository comments) {
        this.comments = comments;
    }

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.COMMENT, NotificationType.COMMENT_REPLY, NotificationType.ANSWER_CHOSEN);
    }

    @Override
    public Map<Long, String> titles(Collection<Long> commentIds) {
        return NotificationPosts.byTarget(comments.postTitles(commentIds));
    }
}
