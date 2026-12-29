package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.member.User;
import com.javaboard.dto.board.CommentForm;
import com.javaboard.dto.board.HoldsLinks;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Notes in the board's log which addresses the site changed in a post or comment (as written → as stored), so an
 * administrator can tell who posts affiliate links and that a link was changed rightly (user decision 2026-12-29).
 */
@Component
public class LinkChangeLog {

    private static final int MAX_LINKS = 10;
    private static final int MAX_ADDRESS = 1000;

    private final AuditRecorder auditRecorder;
    private final ArticleQueryService articles;

    public LinkChangeLog(AuditRecorder auditRecorder, ArticleQueryService articles) {
        this.auditRecorder = auditRecorder;
        this.articles = articles;
    }

    @EventListener
    public void onSaved(ArticleSavedEvent event) {
        if (!event.form().changedLinks().isEmpty()) {
            Article article = articles.find(event.board(), event.articleId());
            record(AuditAction.ARTICLE_LINK_CHANGE, article.getAuthor(), event.board(), article.getId(), article.isSecret(), event.form());
        }
    }

    /** A comment was written or edited, told in the transaction that saves it. */
    public record CommentSaved(Board board, boolean secretPost, ArticleComment comment, CommentForm form) {
    }

    @EventListener
    public void onCommentSaved(CommentSaved event) {
        if (!event.form().changedLinks().isEmpty()) {
            var comment = event.comment();
            record(AuditAction.COMMENT_LINK_CHANGE, comment.getAuthor(), event.board(), comment.getId(),
                    event.secretPost() || comment.isSecret(), event.form());
        }
    }

    private void record(AuditAction action, User writer, Board board, Long id, boolean secret, HoldsLinks form) {
        var detail = new StringBuilder("board=" + board.getCode() + ", links=" + form.changedLinks().size());
        if (!secret && board.getListScope() == ListScope.ALL) {
            form.changedLinks().entrySet().stream().limit(MAX_LINKS).forEach(link -> detail.append('\n').append(cut(link.getKey()))
                    .append(" → ").append(cut(link.getValue())));
        }
        auditRecorder.recordBoardAction(action, writer, board.getId(), id, detail.toString());
    }

    private static String cut(String address) {
        return address.length() <= MAX_ADDRESS ? address : address.substring(0, MAX_ADDRESS) + "…";
    }
}
