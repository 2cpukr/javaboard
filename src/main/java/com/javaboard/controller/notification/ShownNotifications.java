package com.javaboard.controller.notification;

import com.javaboard.dto.board.ArticleComments;
import com.javaboard.dto.board.CommentView;
import com.javaboard.service.notification.NotificationQueryService;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * A post's page and the member's unread notifications about what it shows (its comments on this page, the reply to their
 * post that it is): seeing them there is reading them. The page is drawn with them read already, so the numbers of
 * {@link NotificationAdvice} are lowered here, and carries their ids ({@code shownNotifications}); the browser reports
 * them once the page is shown (site-ui/read-posts.js, {@code POST /notifications/read}), as it may only have been fetched
 * ahead of a click. A member without unread notifications costs no query.
 */
@Component
public class ShownNotifications {

    private final NotificationQueryService queries;

    public ShownNotifications(NotificationQueryService queries) {
        this.queries = queries;
    }

    /** Adds what the page of this post, with these comments, reads for the member ({@code null}: not one). */
    public void add(Model model, Long memberId, Long articleId, ArticleComments comments) {
        if (memberId == null || !(model.getAttribute("unreadNotifications") instanceof Long unread) || unread == 0) {
            return;
        }
        var shown = queries.unreadAbout(memberId, articleId, comments.items().stream().map(CommentView::id).toList());
        if (shown.isEmpty()) {
            return;
        }
        var left = Math.max(unread - shown.size(), 0);
        model.addAttribute("shownNotifications", shown);
        model.addAttribute("unreadNotifications", left);
        if (model.containsAttribute("loginAlert")) {
            model.addAttribute("loginAlert", left == 0 ? null : left);
        }
    }
}
