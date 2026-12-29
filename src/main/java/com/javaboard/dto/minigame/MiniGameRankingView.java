package com.javaboard.dto.minigame;

import com.javaboard.dto.ranking.RankingView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The ranking of one mini game, for its page and the app. */
@Schema(description = "미니 게임의 게임 순위(딴 포인트 - 잃은 포인트, 마이너스일 수 있음, 최대 10명)")
public record MiniGameRankingView(
        @Schema(description = "오늘") List<RankingView.Place> today,
        @Schema(description = "지난주(월요일부터 일요일까지)") List<RankingView.Place> lastWeek) {
}
