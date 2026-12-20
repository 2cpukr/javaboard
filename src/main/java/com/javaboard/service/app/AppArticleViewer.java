package com.javaboard.service.app;

import com.javaboard.domain.board.Board;
import com.javaboard.controller.board.AttachmentController;
import com.javaboard.dto.app.AppArticleView;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.service.attachment.AttachmentQueryService;
import com.javaboard.service.board.ArticleViewQuery;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.ArticleVoteService;
import com.javaboard.service.board.ArticleViews;
import com.javaboard.service.giveaway.GiveawayBoards;
import com.javaboard.service.giveaway.GiveawayQueryService;
import com.javaboard.service.poll.PollQueryService;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.CommentQueryService;
import org.springframework.stereotype.Component;

/**
 * One post for the app, opened under the web's rules ({@link ArticleReading}: secret posts, points, closed posts):
 * the post, the reader's permissions, the comments, the attachments, votes, scrap and poll, whose addresses are the app's
 * ({@code /api/v1/boards/...}, asked with the token). Views count once per app sign-in or address, never the author's own.
 */
@Component
public class AppArticleViewer {

    private final ArticleReading reading;
    private final ArticleViewQuery articles;
    private final CommentQueryService comments;
    private final AttachmentQueryService attachments;
    private final ArticleViews views;
    private final ArticleVoteService votes;
    private final ArticleScrapService scraps;
    private final PollQueryService polls;
    private final GiveawayQueryService giveaways;
    private final GiveawayBoards giveawayBoards;

    public AppArticleViewer(ArticleReading reading, ArticleViewQuery articles, CommentQueryService comments,
                            AttachmentQueryService attachments, ArticleViews views, ArticleVoteService votes,
                            ArticleScrapService scraps, PollQueryService polls,
                            GiveawayQueryService giveaways, GiveawayBoards giveawayBoards) {
        this.reading = reading;
        this.articles = articles;
        this.comments = comments;
        this.attachments = attachments;
        this.views = views;
        this.votes = votes;
        this.scraps = scraps;
        this.polls = polls;
        this.giveaways = giveaways;
        this.giveawayBoards = giveawayBoards;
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
                .replace("src=\"" + web, "src=\"" + AttachmentController.APP + web)
                .replace("srcset=\"" + web, "srcset=\"" + AttachmentController.APP + web)
                .replace(", " + web, ", " + AttachmentController.APP + web));
    }

    /** {@code readerKey} tells readers apart for the view count (the app sign-in, or the address). */
    public AppArticleView view(Board board, Long id, Long viewerId, BoardPermissions permissions, String readerKey) {
        var opened = reading.openPage(board, id, viewerId, false, permissions);
        views.count(readerKey, opened.head(), viewerId);
        var article = appImages(board, articles.view(board, opened, viewerId, permissions));
        // Administrators cannot sign in to the app, so the scrap state is a member's.
        return new AppArticleView(article, permissions,
                comments.of(board, id, viewerId, permissions.manage(), permissions, 1),
                attachments.ofPost(board, id, "/api/v1/boards/" + board.getCode() + "/" + id, permissions),
                board.getVoting().any() ? votes.panel(board, id, viewerId) : null,
                scraps.state(board, id, viewerId, false), polls.panel(id, viewerId, article.mine(), permissions),
                giveawayBoards.mayHave(board) ? giveaways.panel(id, viewerId, article.mine(), permissions) : null);
    }
}
