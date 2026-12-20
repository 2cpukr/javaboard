package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** One mini game turned on, for the app's games list; the app opens the games it has a screen for by {@code key}. */
@Schema(description = "켜진 미니 게임")
public record AppMiniGameView(
        @Schema(description = "게임 열쇠(앱이 화면을 고름)", example = "snail") String key,
        @Schema(description = "이름", example = "달팽이 경주") String name,
        @Schema(description = "한 줄 설명") String summary) {
}
