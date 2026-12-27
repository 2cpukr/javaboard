package com.javaboard.service.post;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.attachment.PostAttachments;
import com.javaboard.dto.board.ArticleComments;
import com.javaboard.dto.board.ArticleVotes;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CommentView;
import com.javaboard.dto.giveaway.GiveawayView;
import com.javaboard.dto.poll.PollView;
import com.javaboard.service.attachment.AttachmentQueryService;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.ArticleVoteService;
import com.javaboard.service.board.VisitorCache;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.giveaway.GiveawayBoards;
import com.javaboard.service.giveaway.GiveawayQueryService;
import com.javaboard.service.poll.PollQueryService;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * What a post's page shows under the post, the same on the web ({@code BoardReadController}) and in the app
 * ({@code AppArticleViewer}): a page of comments, the attachments, votes, the scrap state, the poll and the giveaway.
 * Boards without votes and boards that never have giveaways pay no query for them.
 */
@Component
public class PostPanels {

    /**
     * The panels; {@code votes}, {@code scrapped}, {@code poll} and {@code giveaway} are {@code null} where the board
     * or the post has none.
     */
    public record Panels(ArticleComments comments, PostAttachments attachments, ArticleVotes votes, Boolean scrapped,
                         PollView poll, GiveawayView giveaway) {
    }

    private final CommentQueryService comments;
    private final AttachmentQueryService attachments;
    private final ArticleVoteService votes;
    private final ArticleScrapService scraps;
    private final PollQueryService polls;
    private final GiveawayQueryService giveaways;
    private final GiveawayBoards giveawayBoards;
    private final VisitorCache visitorCache;

    public PostPanels(CommentQueryService comments, AttachmentQueryService attachments, ArticleVoteService votes,
                      ArticleScrapService scraps, PollQueryService polls, GiveawayQueryService giveaways,
                      GiveawayBoards giveawayBoards, VisitorCache visitorCache) {
        this.comments = comments;
        this.attachments = attachments;
        this.votes = votes;
        this.scraps = scraps;
        this.polls = polls;
        this.giveaways = giveaways;
        this.giveawayBoards = giveawayBoards;
        this.visitorCache = visitorCache;
    }

    /**
     * The panels of the opened {@code post}. {@code postUrl} is where the attachment links start ({@code /boards/...} or the
     * app's {@code /api/v1/boards/...}). The comment page is the one holding {@code commentId} when given (a link to a
     * comment), else {@code commentPage}. {@code administrator}: an administrator account (scraps are members' own).
     * Visitors all see the same panels, so while the site is busy they get kept ones ({@link VisitorCache#whenBusy}).
     */
    public Panels of(Board board, ArticleHead post, boolean author, Long viewerId, boolean administrator,
                     BoardPermissions permissions, String postUrl, Long commentId, int commentPage) {
        if (viewerId == null && !permissions.manage()) {
            return visitorCache.whenBusy("panels", () -> read(board, post, author, null, administrator, permissions, postUrl,
                    commentId, commentPage), postUrl, Optional.ofNullable(commentId), commentPage);
        }
        return read(board, post, author, viewerId, administrator, permissions, postUrl, commentId, commentPage);
    }

    /**
     * The comment the board's skin shows once more under the post's text ({@code BoardSkin.pickedComment}), {@code null} for
     * none or once it is deleted; {@code shown}: the page's comments, where it may be already.
     */
    public CommentView picked(Board board, ArticleHead post, Long commentId, ArticleComments shown, Long viewerId,
                              BoardPermissions permissions) {
        return commentId == null ? null : comments.one(board, post, commentId, shown, viewerId, permissions).orElse(null);
    }

    private Panels read(Board board, ArticleHead post, boolean author, Long viewerId, boolean administrator,
                        BoardPermissions permissions, String postUrl, Long commentId, int commentPage) {
        var id = post.getId();
        int page = commentId != null ? comments.pageOf(board, id, commentId) : commentPage;
        return new Panels(comments.of(board, id, post.getAuthorId(), viewerId, permissions.moderate(), permissions, page),
                attachments.ofPost(board, id, postUrl, permissions),
                board.getVoting().any() ? votes.panel(board, post, viewerId) : null,
                scraps.state(board, id, viewerId, administrator),
                polls.panel(id, viewerId, author, permissions),
                giveawayBoards.mayHave(board) ? giveaways.panel(id, viewerId, author, permissions) : null);
    }
}
