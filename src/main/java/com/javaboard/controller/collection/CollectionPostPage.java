package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.controller.board.OriginalLinks;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.CommentPageLinks;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.attachment.AttachmentQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.share.PostShares;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.boardtext.PostNotices;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.post.PostReader;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * What the page of a post opened from a collection shows: the post, what it pays (a question's reward), its files, its
 * comments and the member's footer.
 * The author's signature, votes, polls and what else the board's skin adds stay on the board's own page.
 */
@Component
class CollectionPostPage {

    private final PostReader posts;
    private final BoardAccess access;
    private final AttachmentQueryService attachments;
    private final CommentQueryService comments;
    private final PostShares shares;
    private final CollectionFooters footers;
    private final BoardSkins skins;
    private final PostNotices notices;

    CollectionPostPage(PostReader posts, BoardAccess access, AttachmentQueryService attachments, CommentQueryService comments,
                       PostShares shares, CollectionFooters footers, BoardSkins skins,
                              PostNotices notices) {
        this.posts = posts;
        this.access = access;
        this.attachments = attachments;
        this.comments = comments;
        this.shares = shares;
        this.footers = footers;
        this.skins = skins;
        this.notices = notices;
    }

    void add(Model model, PostCollection collection, Board board, Long id, int commentPage, DatabaseUserPrincipal principal,
             Authentication authentication, HttpServletRequest request) {
        var viewerId = BoardPages.userId(principal);
        var permissions = access.permissions(authentication, board, id);
        var opened = posts.open(board, id, viewerId, permissions,
                VisitorIdentity.of(request, authentication).map(VisitorIdentity::key));
        permissions = permissions.on(opened.post().head());
        var article = OriginalLinks.add(board, permissions, opened.article());
        var files = attachments.ofPost(board, id, BoardPages.postPath(board.getCode(), id), permissions);
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("permissions", permissions);
        model.addAttribute("article", article);
        model.addAttribute("rewardBox", skins.of(board.getSkin()).rewardBox(board, opened.post().head()).orElse(null));
        model.addAttribute("attachments", files);
        model.addAttribute("postNotice", notices.of(board));
        model.addAttribute("share", shares.of(board, article, files));
        model.addAttribute("comments", comments.of(board, id, opened.post().head().getAuthorId(), viewerId,
                permissions.moderate(), permissions, commentPage));
        model.addAttribute("commentLinks", new CommentPageLinks(ArticleSearch.NONE, 1));
        model.addAttribute("canLock", viewerId != null && permissions.moderate());
        model.addAttribute("footer", footers.html(collection));
    }
}
