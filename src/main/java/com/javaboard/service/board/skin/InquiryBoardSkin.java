package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.repository.board.ArticleSummaryRepository;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 1:1 문의: number, title, asker, 답변 대기 / 답변 완료 and date. A question is answered while its last comment is
 * someone else's than its author's (on such a board only administrators and board managers can), so one asked again
 * under the answer waits once more; managers also get the list of questions waiting for an answer
 * (service/board/inquiry/InquiryWaiting). Picking it suggests always-secret posts listed only to their authors, without
 * votes, reports or scraps.
 */
@Component
@Order(30)
class InquiryBoardSkin implements BoardSkin {

    private final ArticleSummaryRepository summaries;

    InquiryBoardSkin(ArticleSummaryRepository summaries) {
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
        extras.put("answered", summaries.answered(board.getId(), list.ids()));
        // Managers see how many questions wait for an answer (InquiryWaitingController lists them).
        extras.put("waitingCount", permissions.manage() ? summaries.countUnanswered(board.getId()) : null);
        return extras;
    }

    @Override
    public Map<Long, RowBadge> columnBadges(Board board, ArticleListView list) {
        return RowBadge.answers(list, summaries.answered(board.getId(), list.ids()));
    }

    @Override
    public String waitingPath(String base) {
        return base + "/waiting"; // InquiryWaitingController
    }

    @Override
    public String suggestedSettings() {
        return "secretMode=ALWAYS listScope=OWN useRecommend=false useDisrecommend=false showVotesInList=false "
                + "useReport=false useScrap=false";
    }
}
