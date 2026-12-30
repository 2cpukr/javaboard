package com.javaboard.service.board.inquiry;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.board.skin.QuestionBoardSkin;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 1:1 문의: number, title, asker, 답변 대기 / 답변 완료 and date ({@link QuestionBoardSkin}). Managers also get the list of
 * questions waiting for an answer ({@link InquiryWaiting}), so it is kept with them. Picking it suggests always-secret
 * posts listed only to their authors, without votes, reports or scraps.
 */
@Component
@Order(30)
class InquiryBoardSkin extends QuestionBoardSkin {

    private final InquiryCounts counts;

    InquiryBoardSkin(ArticleSummaryRepository summaries, InquiryCounts counts) {
        super(summaries);
        this.counts = counts;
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
    public String description() {
        return "쓴 회원과 관리자만 보는 문의";
    }

    @Override
    public Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        var extras = new HashMap<>(super.listExtras(board, list, permissions));
        // Managers see how many questions wait for an answer (InquiryWaitingController lists them).
        extras.put("waitingCount", permissions.manage() ? counts.waiting(board.getId()) : null);
        return extras;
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
