package com.javaboard.service.board.inquiry;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.member.PersonalViewPace;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * A post's personal values whole ("개인정보 보기" of 상담 문의), which its page shows hidden in part
 * ({@link SkinFields#shown}): each sight is in the boards' audit log, and there are only so many
 * ({@link InquiryViewLimit}).
 */
@Service
public class InquiryPersonalInfo {

    /**
     * @param values the hidden values whole, in the page's order
     * @param author the author as shown when a visitor wrote the post, or {@code null} when a member did
     */
    public record Whole(List<String> values, String author) {
    }

    private final ArticleQueryService articles;
    private final SkinFields skinFields;
    private final MemberRecords accounts;
    private final InquiryViewLimit limit;
    private final PersonalViewPace pace;
    private final AuditRecorder auditRecorder;
    private final NewTransaction transaction;

    public InquiryPersonalInfo(ArticleQueryService articles, SkinFields skinFields, MemberRecords accounts,
                               InquiryViewLimit limit, PersonalViewPace pace, AuditRecorder auditRecorder,
                               NewTransaction transaction) {
        this.articles = articles;
        this.skinFields = skinFields;
        this.accounts = accounts;
        this.limit = limit;
        this.pace = pace;
        this.auditRecorder = auditRecorder;
        this.transaction = transaction;
    }

    /**
     * For someone who manages the board (the caller has checked); 404 for a post without personal values, 429 past the
     * limit. The transaction ends before an excess is told, so the alert outlives the refusal.
     */
    public Whole view(Board board, Long articleId, Long viewerId) {
        try {
            return transaction.get(() -> read(board, articleId, viewerId));
        } catch (PersonalViewPace.Exceeded e) {
            pace.tell(e);
            throw e;
        }
    }

    private Whole read(Board board, Long articleId, Long viewerId) {
        var article = articles.head(board, articleId);
        var values = skinFields.personal(board, article.getExtras());
        if (values.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다.");
        }
        var viewer = accounts.find(viewerId)
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "로그인이 필요합니다."));
        limit.check(viewer, articleId);
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_PERSONAL_VIEW, viewer, board.getId(), articleId,
                "board=" + board.getCode());
        var visitor = article.getAuthorId() == null && article.getExtras().get(GuestInquiryBoardSkin.NAME) instanceof String name
                ? GuestInquiryBoardSkin.visitor(name) : null;
        return new Whole(values, visitor);
    }
}
