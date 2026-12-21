package com.javaboard.service.board.jobs;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.skin.JobBoardSkin;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

/**
 * 구인 posts ({@link JobBoardSkin}): their author or a board manager closes one at once (the 마감 button, for good,
 * audited {@code JOB_CLOSE}); a closing date is at most {@link JobBoardSkin#MAX_DAYS} days ahead and, on a new post,
 * not before today (an edit may move it, also to reopen a post past it).
 */
@Service
public class JobPostings {

    private final ArticleQueryService articles;
    private final JobBoardSkin skin;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;

    public JobPostings(ArticleQueryService articles, JobBoardSkin skin, AuditRecorder auditRecorder,
                       EntityManager entityManager) {
        this.articles = articles;
        this.skin = skin;
        this.auditRecorder = auditRecorder;
        this.entityManager = entityManager;
    }

    @Transactional
    public void close(Board board, Long articleId, Long memberId, boolean manager) {
        if (!JobBoardSkin.ID.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        var article = articles.findVisible(board, articleId, memberId, manager);
        BoardAccess.require(manager || article.isWrittenBy(memberId), "공고를 쓴 회원만 마감할 수 있습니다.");
        entityManager.refresh(article, LockModeType.PESSIMISTIC_WRITE);
        var job = skin.job(article, null);
        if (!job.open()) {
            throw new BusinessException(HttpStatus.CONFLICT, job.closed() ? JobBoardSkin.CLOSED_NOTICE
                    : JobBoardSkin.EXPIRED_NOTICE);
        }
        article.useExtras(article.getExtras().with(Map.of(JobBoardSkin.STATUS, JobBoardSkin.CLOSED)));
        auditRecorder.recordBoardAction(AuditAction.JOB_CLOSE, entityManager.getReference(User.class, memberId),
                board.getId(), articleId, "board=" + board.getCode() + ", deadline=" + job.deadline());
    }

    /** Runs after the skin fields are stored, so the post's closing date is the one sent. */
    @EventListener
    @Order(ArticleSavedEvent.AFTER_FIELDS)
    public void onArticleSaved(ArticleSavedEvent event) {
        if (!JobBoardSkin.ID.equals(event.board().getSkin())) {
            return;
        }
        var deadline = skin.job(articles.find(event.board(), event.articleId()), null).deadline();
        if (deadline == null) {
            return;
        }
        LocalDate today = skin.today();
        if (event.created() && deadline.isBefore(today)) {
            throw new BusinessException(HttpStatus.CONFLICT, "extras[deadline]", "마감일은 오늘 이후로 입력하세요.");
        }
        if (deadline.isAfter(today.plusDays(JobBoardSkin.MAX_DAYS))) {
            throw new BusinessException(HttpStatus.CONFLICT, "extras[deadline]",
                    "마감일은 " + JobBoardSkin.MAX_DAYS + "일 안으로 입력하세요.");
        }
    }
}
