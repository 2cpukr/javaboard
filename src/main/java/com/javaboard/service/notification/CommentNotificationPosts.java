package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.service.board.comment.SiteCommentWriters;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The post a comment or a reply to a comment was written on, for the notifications page. */
@Component
class CommentNotificationPosts implements NotificationPosts {

    private final ArticleCommentRepository comments;
    private final SiteCommentWriters siteWriters;

    CommentNotificationPosts(ArticleCommentRepository comments, SiteCommentWriters siteWriters) {
        this.siteWriters = siteWriters;
        this.comments = comments;
    }

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.COMMENT, NotificationType.COMMENT_REPLY, NotificationType.ANSWER_CHOSEN,
                NotificationType.COMMENT_CLOSED, NotificationType.COMMENT_REOPENED);
    }

    @Override
    public Map<Long, Post> posts(Collection<Long> commentIds) {
        return comments.postTitles(commentIds).stream().collect(Collectors.toMap(row -> (Long) row[0],
                row -> new Post((String) row[1], (Long) row[2], (Long) row[3],
                        row[4] == null ? null : siteWriters.name((String) row[4]))));
    }
}
