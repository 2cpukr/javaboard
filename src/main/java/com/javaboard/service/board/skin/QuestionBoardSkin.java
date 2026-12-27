package com.javaboard.service.board.skin;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.repository.board.ArticleSummaryRepository;

import java.util.Map;

/**
 * What the skins whose posts are questions to the board's managers share (1:1 문의, 상담 문의): the list with 답변 대기 / 답변
 * 완료, and on a question asked again the managers' 답변 완료로 button under that comment ({@link AskedAgain}). A question is
 * answered while its last comment is someone else's than its author's (on such a board only administrators and board
 * managers can) or needs no answer, so one asked again under the answer waits once more.
 */
public abstract class QuestionBoardSkin implements BoardSkin {

    protected final ArticleSummaryRepository summaries;

    protected QuestionBoardSkin(ArticleSummaryRepository summaries) {
        this.summaries = summaries;
    }

    @Override
    public String listFragment() {
        return "board/skins/inquiry :: list";
    }

    @Override
    public Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        return Map.of("answered", summaries.answered(board.getId(), list.ids()));
    }

    @Override
    public Map<Long, RowBadge> columnBadges(Board board, ArticleListView list) {
        return RowBadge.answers(list, summaries.answered(board.getId(), list.ids()));
    }

    @Override
    public String commentFragment() {
        return "board/skins/inquiry-comment :: comment";
    }

    @Override
    public Map<String, Object> managerExtras(Board board, ArticleHead article) {
        return AskedAgain.of(article, summaries).map(asked -> Map.<String, Object>of("askedAgain", asked)).orElse(Map.of());
    }
}
