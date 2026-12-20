package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Board managers copying or moving a post, gnuboard-style, against spam and posts on the wrong board. The manager must
 * manage both boards. A copy is a new first post on the target board with the same author, text, times, views, vote
 * counts, votes and comments; the modules copy their own data ({@link ArticleCopiedEvent}). A move is a copy and then
 * the original deleted as a manager deletes it (the author keeps their points); a post with replies cannot be moved.
 * The comment saying where it came from is {@link ArticleCopyNote}. Audited {@code ARTICLE_COPY}/{@code ARTICLE_MOVE}
 * on the target board.
 */
@Service
public class ArticleCopyService {

    private final ArticleQueryService query;
    private final ArticleRepository articles;
    private final ArticleRowsCopier rows;
    private final ArticleService articleService;
    private final ArticleCopyNote note;
    private final UserRepository users;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public ArticleCopyService(ArticleQueryService query, ArticleRepository articles, ArticleRowsCopier rows,
                              ArticleService articleService, ArticleCopyNote note,
                              UserRepository users, AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.query = query;
        this.articles = articles;
        this.rows = rows;
        this.articleService = articleService;
        this.note = note;
        this.users = users;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** Copies (or moves) the post to {@code target}; returns the new post's id. */
    @Transactional
    public Long copy(Board source, Long id, Board target, Long managerId, BoardPermissions sourcePermissions,
                     BoardPermissions targetPermissions, boolean move) {
        BoardAccess.require(sourcePermissions.manage(), "게시판 관리자만 글을 복사·이동할 수 있습니다.");
        BoardAccess.require(targetPermissions.manage(), "관리하는 게시판으로만 복사·이동할 수 있습니다.");
        var manager = users.findById(managerId)
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "회원만 글을 복사·이동할 수 있습니다."));
        // A move locks the post first (only here, not on comment writes), so no comment lands between copy and delete.
        var article = move ? articles.lockOnBoard(source.getId(), id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."))
                : query.find(source, id);
        if (move) {
            if (source.getId().equals(target.getId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "target", "같은 게시판으로는 이동할 수 없습니다.");
            }
            articleService.requireNoReplies(article, "답글이 달린 글은 이동할 수 없습니다.");
        }
        var copy = articles.saveAndFlush(Article.copyOf(article, target));
        copy.startThread();
        rows.copy(article, copy);
        events.publishEvent(new ArticleCopiedEvent(id, target, copy.getId(), managerId, move, source.getId()));
        note.leave(copy, source, manager, move);
        articles.recountComments(target.getId(), copy.getId());
        auditRecorder.recordBoardAction(move ? AuditAction.ARTICLE_MOVE : AuditAction.ARTICLE_COPY, manager,
                target.getId(), copy.getId(), "board=" + target.getCode() + ", from=" + source.getCode() + "/" + id);
        if (move) {
            articleService.remove(source, article, managerId, false);
        }
        return copy.getId();
    }
}
