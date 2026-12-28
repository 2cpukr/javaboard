package com.javaboard.service.app;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.analytics.SiteAnalytics.PostKind;
import com.javaboard.service.board.BoardAccess;
import org.springframework.stereotype.Component;

/**
 * What the member app may tell Google Analytics about a post it opened, decided here so the app needs no rules of its
 * own: titles as on the web page ({@link SiteAnalytics#sendsTitle}), and nothing at all for a secret post or a 1:1
 * question (a board listing only one's own posts).
 */
@Component
public class AppAnalytics {

    private final SiteAnalytics analytics;
    private final BoardAccess access;

    public AppAnalytics(SiteAnalytics analytics, BoardAccess access) {
        this.analytics = analytics;
        this.access = access;
    }

    /** The screen name to send: the post's title or its board's name; {@code null} to send nothing. */
    String title(Board board, ArticleView article) {
        if (!analytics.app() || article.secret() || board.getListScope() == ListScope.OWN) {
            return null;
        }
        var kind = access.permissions(null, board).read() ? PostKind.PUBLIC : PostKind.MEMBERS_ONLY;
        return analytics.sendsTitle(kind) ? article.title() : board.getName();
    }
}
