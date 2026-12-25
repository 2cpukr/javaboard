package com.javaboard.service.board.inquiry;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
import com.javaboard.service.board.skin.AskedAgain;
import com.javaboard.service.member.MemberRecords;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Whether what an asker wrote after the answer needs one more: a board manager marks that it does not (a mere
 * "감사합니다"), so the question waits no more for any of them, until its author writes again; or takes the mark back.
 */
@Service
public class InquirySettler {

    private final InquiryBoards boards;
    private final ArticleQueryService articles;
    private final ArticleRepository posts;
    private final ArticleSummaryRepository summaries;
    private final BoardManagers managers;
    private final BoardTodos todos;
    private final MemberRecords users;
    private final AuditRecorder auditRecorder;

    public InquirySettler(InquiryBoards boards, ArticleQueryService articles, ArticleRepository posts,
                          ArticleSummaryRepository summaries, BoardManagers managers, BoardTodos todos,
                          MemberRecords users, AuditRecorder auditRecorder) {
        this.boards = boards;
        this.articles = articles;
        this.posts = posts;
        this.summaries = summaries;
        this.managers = managers;
        this.todos = todos;
        this.users = users;
        this.auditRecorder = auditRecorder;
    }

    /**
     * {@code commentId}: what the asker wrote last, as the manager saw it; 409 when the comments have changed since. Not
     * an edit, so the question's change time stays.
     */
    @Transactional
    public void settle(Board board, Long articleId, Long commentId, boolean settled, Long managerId, boolean manager) {
        BoardAccess.require(manager, "게시판 관리자만 바꿀 수 있습니다.");
        if (!boards.contains(board.getId())) {
            throw ArticleQueryService.notFound();
        }
        var last = AskedAgain.of(articles.lock(board, articleId), summaries)
                .filter(asked -> asked.commentId().equals(commentId))
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "그 사이 댓글이 바뀌었습니다. 화면을 새로 고쳐 확인하세요."));
        if (last.settled() == settled) {
            return; // pressed twice, or by two managers
        }
        posts.markSettled(board.getId(), articleId, settled ? commentId : null);
        if (settled) {
            managers.done(NotificationType.INQUIRY, List.of(articleId));
        }
        todos.changed();
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_SETTLE, member(managerId), board.getId(), articleId,
                "board=" + board.getCode() + ", comment=" + commentId + ", settled=" + settled);
    }

    private User member(Long id) {
        return users.find(id).orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "로그인이 필요합니다."));
    }
}
