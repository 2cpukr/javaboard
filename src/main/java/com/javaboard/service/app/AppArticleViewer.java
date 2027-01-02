package com.javaboard.service.app;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.app.AppArticleView;
import com.javaboard.dto.app.AppWait;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.OwnPosts;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.boardtext.PostNotices;
import com.javaboard.service.post.PostPanels;
import com.javaboard.service.post.PostReader;
import com.javaboard.service.posting.PostingKind;
import com.javaboard.service.posting.PostingLimits;
import com.javaboard.service.report.AiHeldPosts;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * One post for the app, opened and filled like the web page ({@link PostReader}, {@link PostPanels}; the rules of
 * {@link ArticleReading}: secret posts, points, closed posts):
 * the post, the reader's permissions, the comments, the attachments, votes, scrap and poll, whose addresses are the app's
 * ({@code /api/v1/boards/...}, asked with the token). Views count once per app sign-in or address, never the author's own.
 */
@Component
public class AppArticleViewer {

    private final PostReader posts;
    private final PostPanels panels;
    private final BoardSkins skins;
    private final PostingLimits limits;
    private final AppAnalytics analytics;
    private final OwnPosts ownPosts;
    private final AiHeldPosts held;
    private final PostNotices notices;

    public AppArticleViewer(PostReader posts, PostPanels panels, BoardSkins skins, PostingLimits limits,
                            AppAnalytics analytics, OwnPosts ownPosts, AiHeldPosts held,
                              PostNotices notices) {
        this.held = held;
        this.notices = notices;
        this.ownPosts = ownPosts;
        this.analytics = analytics;
        this.limits = limits;
        this.skins = skins;
        this.posts = posts;
        this.panels = panels;
    }

    /**
     * The post with its editor images ({@code /boards/<code>/images/<id>}, in {@code src} and {@code srcset}) at their
     * app addresses under {@code /api/v1}, which take the app's token (a members-only board's images need it).
     */
    static ArticleView appImages(Board board, ArticleView article) {
        if (article.contentHtml() == null) {
            return article;
        }
        var web = "/boards/" + board.getCode() + "/images/";
        return article.withContentHtml(article.contentHtml()
                .replace("src=\"" + web, "src=\"" + AppApi.PREFIX + web)
                .replace("srcset=\"" + web, "srcset=\"" + AppApi.PREFIX + web)
                .replace(", " + web, ", " + AppApi.PREFIX + web));
    }

    /** {@code readerKey} tells readers apart for the view count (the app sign-in, or the address). */
    public AppArticleView view(Board board, Long id, Long viewerId, BoardPermissions permissions, String readerKey) {
        var opened = posts.open(board, id, viewerId, permissions, Optional.of(readerKey));
        permissions = permissions.on(opened.post().head());
        var article = appImages(board, opened.article());
        // Administrators cannot sign in to the app, so the scrap state is a member's.
        var shown = panels.of(board, opened.post().head(), article.mine(), viewerId, false, permissions,
                "/api/v1/boards/" + board.getCode() + "/" + id, null, 1);
        return new AppArticleView(article, permissions, shown.comments(), shown.attachments(), shown.votes(),
                shown.scrapped(), shown.poll(), shown.giveaway(), skinState(board, opened, viewerId),
                notices.of(board), commentWait(viewerId, permissions), analytics.title(board, article),
                ownPosts.of(board, opened.post().head(), viewerId, permissions),
                article.mine() && article.secret() ? held.note(id) : null);
    }

    private AppWait commentWait(Long viewerId, BoardPermissions permissions) {
        return viewerId == null || !permissions.comment() ? null
                : AppWait.of(limits.waiting(PostingKind.COMMENT, viewerId, permissions.manage()).orElse(null));
    }

    /** What the board's skin keeps about the post (a question's reward, a trade's status), as the web page gets it. */
    private Map<String, Object> skinState(Board board, PostReader.Opened opened, Long viewerId) {
        var skin = skins.of(board.getSkin());
        return skin.hasPostExtras() ? skin.postExtras(board, opened.post().post().get(), viewerId) : Map.of();
    }
}
