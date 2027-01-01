package com.javaboard.service.market;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.TopPosts;
import com.javaboard.service.message.BlockRules;
import com.javaboard.service.point.BoardPointSettingsService;
import com.javaboard.service.point.PointSettings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The rules of a 중고장터 board in plain words, behind the question mark beside a trade's status on the web and in the
 * app (user decision 2026-12-30): the seller reads what the buttons do, everyone else what to know before buying. Those
 * of putting a post up again are left out, and what the site or board has turned off is not promised.
 */
@Component
public class MarketRules {

    private final BlockRules blocks;
    private final PointSettings points;
    /** Asked for when needed: a board's points hang on the skins, and a skin on these rules. */
    private final ObjectProvider<BoardPointSettingsService> boardPoints;

    private final ObjectProvider<TopPosts> topPosts;

    public MarketRules(BlockRules blocks, PointSettings points, ObjectProvider<BoardPointSettingsService> boardPoints,
                       ObjectProvider<TopPosts> topPosts) {
        this.topPosts = topPosts;
        this.blocks = blocks;
        this.points = points;
        this.boardPoints = boardPoints;
    }

    List<String> of(Board board, boolean seller, long refundPercent, boolean signedIn) {
        return seller ? forSeller(board, refundPercent) : forBuyer(board, signedIn);
    }

    private List<String> forSeller(Board board, long refundPercent) {
        int from = board.getDeleteLockComments();
        var rules = new ArrayList<>(List.of("거래 중이면 보류로 두세요. 글은 그대로 열려 있고, 거래가 깨지면 판매중으로 바꿀 수 있습니다.",
                "완료나 미판매로 끝내면 되돌릴 수 없습니다. 글이 닫혀 글쓴이, 댓글을 단 회원, 관리자만 볼 수 있습니다."
                        + " 댓글을 단 회원에게 알림이 갑니다.",
                (from == 0 ? "" : from == 1 ? "다른 회원의 댓글이나 " : "다른 회원의 댓글이 " + from + "개 이상이거나 ")
                        + "답글이 있으면 글을 지울 수 없습니다."));
        if (points.enabled()) {
            var price = boardPoints.getObject().rules(board.getId());
            if (price.enabled() && price.write() < 0) {
                rules.add(refundPercent > 0 ? "끝내면 글을 쓸 때 낸 포인트의 " + refundPercent + "%를 돌려받습니다. 글을 지우면 돌려받지 않습니다."
                        : "글을 쓸 때 낸 포인트는 거래가 끝나거나 글을 지워도 돌려받지 않습니다.");
            }
        }
        return List.copyOf(rules);
    }

    private List<String> forBuyer(Board board, boolean signedIn) {
        var rules = new ArrayList<>(List.of("완료나 미판매로 끝나면 글이 닫혀 글쓴이, 댓글을 단 회원, 관리자만 볼 수 있습니다.",
                "댓글을 달아 두면 거래가 끝날 때 알림을 받습니다."));
        if (topPosts.stream().anyMatch(source -> !source.of(board).isEmpty())) {
            rules.add("목록 맨 위의 \"광고\"는 판매자가 값을 내고 올린 글입니다. \"일반판매\"를 체크해도 보입니다.");
        }
        if (signedIn && blocks.enabled()) {
            rules.add("마음에 들지 않는 판매자는 이름을 눌러 차단할 수 있습니다.");
        }
        return List.copyOf(rules);
    }
}
