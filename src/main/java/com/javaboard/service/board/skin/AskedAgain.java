package com.javaboard.service.board.skin;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.repository.board.ArticleSummaryRepository;

import java.util.Optional;

/**
 * An answered question (1:1 문의, 상담 문의) whose author wrote again: it waits for an answer once more, unless a manager
 * marked that comment as needing none (답변 완료로 under it, for a mere "감사합니다"; service/board/inquiry/InquirySettler).
 *
 * @param commentId what the author wrote last
 * @param settled   whether it needs no answer
 */
public record AskedAgain(Long commentId, boolean settled) {

    /**
     * Where a question keeps the comment that needs no answer: neither do those before it, and one after it is a question
     * again ({@link ArticleSummaryRepository#ANSWERED}).
     */
    public static final ExtraColumn SETTLED = ExtraColumn.NUMBER_2;

    /** Empty while the last word is someone else's, or nobody answered; a notice on such a board is no question. */
    public static Optional<AskedAgain> of(ArticleHead question, ArticleSummaryRepository summaries) {
        // It takes an answer and a comment after it, and a visitor writes none.
        if (question.isNotice() || question.getCommentCount() < 2 || question.getAuthorId() == null) {
            return Optional.empty();
        }
        return summaries.findAskedAgain(question.getBoard().getId(), question.getId(), question.getAuthorId())
                .map(commentId -> new AskedAgain(commentId,
                        question.getExtras().get(SETTLED) instanceof Long upTo && commentId <= upTo));
    }
}
