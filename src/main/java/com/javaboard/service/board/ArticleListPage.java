package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleSummaryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The page of a board's plain list (no search) that shows a post, so a link to a post of a board without post pages
 * (한줄) opens the list where it is. A notice is on the first page; a post that is gone gives 1.
 */
@Service
public class ArticleListPage {

    private final ArticleSummaryRepository summaries;

    public ArticleListPage(ArticleSummaryRepository summaries) {
        this.summaries = summaries;
    }

    @Transactional(readOnly = true)
    public int of(Board board, Long articleId) {
        return summaries.findOnBoard(board.getId(), articleId).filter(article -> !article.isNotice()).map(article -> {
            long position = summaries.countListedUpTo(board.getId(), article.getThreadNo(), article.getReplyPath());
            int size = Math.max(1, board.getPageRows());
            return (int) Math.max(1, (position + size - 1) / size);
        }).orElse(1);
    }
}
