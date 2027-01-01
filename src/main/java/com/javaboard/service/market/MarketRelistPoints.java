package com.javaboard.service.market;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.service.point.BoardPointSettingsService;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.point.WritePointRule;
import org.springframework.stereotype.Component;

import java.util.OptionalInt;

/** What putting a closed 중고장터 post up again costs: the board's share of a new post's points (끌어 올리기 포인트). */
@Component
public class MarketRelistPoints implements WritePointRule {

    private final MarketBoardSkin skin;
    private final PointSettings settings;
    private final BoardPointSettingsService boards;

    public MarketRelistPoints(MarketBoardSkin skin, PointSettings settings, BoardPointSettingsService boards) {
        this.skin = skin;
        this.settings = settings;
        this.boards = boards;
    }

    @Override
    public OptionalInt points(Board board, ArticleForm form, int write) {
        return form.getStartedFrom() != null && MarketBoardSkin.ID.equals(board.getSkin())
                ? OptionalInt.of(share(board, write)) : OptionalInt.empty();
    }

    /** What the form says about it: " 끌어 올리면 N점을 씁니다.", empty when nothing changes. */
    String note(Board board) {
        var rules = boards.rules(board.getId());
        int points = settings.enabled() && rules.enabled() ? share(board, rules.write()) : 0;
        return points == 0 ? "" : String.format(" 끌어 올리면 %,d점을 %s니다.", Math.abs(points), points < 0 ? "씁" : "받습");
    }

    private int share(Board board, int write) {
        return Math.toIntExact((long) write * skin.optionValues(board).number(MarketBoardSkin.RELIST_PERCENT) / 100);
    }
}
