package com.javaboard.service.board.inquiry;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.board.ArticleQueryService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A 1:1 문의 board's questions waiting for an answer (none yet, or asked again since the last one: the list's 답변
 * 대기), for the board's managers: how many, and a page of them newest first, numbered like the board's list.
 */
@Service
public class InquiryWaiting {

    private final ArticleSummaryRepository summaries;
    private final ArticleQueryService articles;

    public InquiryWaiting(ArticleSummaryRepository summaries, ArticleQueryService articles) {
        this.summaries = summaries;
        this.articles = articles;
    }

    @Transactional(readOnly = true)
    public long count(Board board) {
        return summaries.countUnanswered(board.getId());
    }

    /** Page {@code page} (1-based; past the end shows the last page). */
    @Transactional(readOnly = true)
    public ArticleListView page(Board board, int page, Long viewerId) {
        int requested = PageNavigation.index(page);
        var result = summaries.findUnanswered(board.getId(), PageRequest.of(requested, board.getPageRows()));
        if (requested > 0 && requested >= result.getTotalPages() && result.getTotalPages() > 0) {
            result = summaries.findUnanswered(board.getId(), PageRequest.of(result.getTotalPages() - 1, board.getPageRows()));
        }
        return articles.view(board, result, viewerId);
    }
}
