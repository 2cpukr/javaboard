package com.javaboard.service.board.comment;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.CommentsClosed;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.member.MemberRecords;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Closing one post's comments, to end a quarrel, and opening them again ({@link CommentsClosed}): its author, or a
 * moderator (board manager, administrator, whoever handles its report). The comments already there stay as they are.
 */
@Service
public class CommentClosing {

    private final ArticleRepository articles;
    private final ArticleCommentRepository comments;
    private final ArticleQueryService query;
    private final MemberRecords users;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public CommentClosing(ArticleRepository articles, ArticleCommentRepository comments, ArticleQueryService query,
                          MemberRecords users, AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.articles = articles;
        this.comments = comments;
        this.query = query;
        this.users = users;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** Refuses (409) writing or changing a comment on a post whose comments are closed. */
    static void requireOpen(ArticleHead article) {
        if (article.getCommentsClosed() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, article.getCommentsClosed().notice());
        }
    }

    /**
     * Why the author cannot close the post's comments yet: fewer of others than the board asks for
     * ({@link Board#getCloseCommentsFrom()}), so that nobody closes a post only to get none. {@code null} when they can, or
     * when the comments are closed already; whether they may at all is {@link CommentsClosed#changeable}.
     */
    @Transactional(readOnly = true)
    public String tooFew(Board board, ArticleHead article, Long authorId) {
        int from = board.getCloseCommentsFrom();
        if (article.getCommentsClosed() != null || from == 0) {
            return null;
        }
        long now = comments.countLiveByOthers(board.getId(), article.getId(), authorId);
        return now >= from ? null
                : "다른 회원의 댓글이 " + from + "개 이상일 때 닫을 수 있습니다. 지금은 " + now + "개입니다.";
    }

    /** Not an edit, so the post's change time stays. Closing closed comments changes nothing, nor who closed them. */
    @Transactional
    public void close(Board board, Long id, Long memberId, boolean closed, boolean moderator) {
        // Locked: the author opening them and a moderator closing them at the same moment take their turns.
        var article = query.lock(board, id);
        if (article.getCommentsClosed() == CommentsClosed.MANAGER && !moderator && article.isWrittenBy(memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "관리자가 닫은 댓글은 관리자만 열 수 있습니다.");
        }
        BoardAccess.require(CommentsClosed.changeable(board, article, memberId, moderator), "이 글의 댓글을 닫거나 열 수 없습니다.");
        if (closed == (article.getCommentsClosed() != null)) {
            return;
        }
        var tooFew = closed && !moderator ? tooFew(board, article, memberId) : null;
        if (tooFew != null) {
            throw new BusinessException(HttpStatus.CONFLICT, tooFew);
        }
        var by = article.isWrittenBy(memberId) ? CommentsClosed.AUTHOR : CommentsClosed.MANAGER;
        articles.closeComments(board.getId(), id, closed ? by : null);
        events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), id));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_COMMENTS_CLOSE, users.find(memberId).orElseThrow(), board.getId(), id,
                "board=" + board.getCode() + ", closed=" + closed + (by == CommentsClosed.AUTHOR ? "" : ", moderated=true"));
    }
}
