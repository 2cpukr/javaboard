package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.board.comment.CommentQueryService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 1:1 문의: number, title, asker, 답변 대기 / 답변 완료 and date. A question counts as answered once someone other
 * than its author commented on it (on such a board only administrators and board managers can); managers also get the
 * list of questions waiting for an answer (service/board/inquiry/InquiryWaiting). Picking it suggests
 * always-secret posts listed only to their authors, without votes, reports or scraps.
 */
@Component
@Order(30)
class InquiryBoardSkin implements BoardSkin {

    private final CommentQueryService comments;
    private final ArticleSummaryRepository summaries;

    InquiryBoardSkin(CommentQueryService comments, ArticleSummaryRepository summaries) {
        this.comments = comments;
        this.summaries = summaries;
    }

    @Override
    public String id() {
        return "inquiry";
    }

    @Override
    public String label() {
        return "1:1 문의";
    }

    @Override
    public String listFragment() {
        return "board/skins/inquiry :: list";
    }

    @Override
    public Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        var extras = new HashMap<String, Object>();
        extras.put("answered", answered(board, list));
        // Managers see how many questions wait for an answer (InquiryWaitingController lists them).
        extras.put("waitingCount", permissions.manage() ? summaries.countUnanswered(board.getId()) : null);
        return extras;
    }

    @Override
    public Map<Long, RowBadge> columnBadges(Board board, ArticleListView list) {
        return RowBadge.answers(list, answered(board, list));
    }

    @Override
    public String waitingPath(String base) {
        return base + "/waiting"; // InquiryWaitingController
    }

    private Set<Long> answered(Board board, ArticleListView list) {
        return comments.answered(board.getId(), list.rows().stream().map(ArticleRow::id).toList());
    }

    @Override
    public String suggestedSettings() {
        return "secretMode=ALWAYS listScope=OWN useRecommend=false useDisrecommend=false showVotesInList=false "
                + "useReport=false useScrap=false";
    }
}
