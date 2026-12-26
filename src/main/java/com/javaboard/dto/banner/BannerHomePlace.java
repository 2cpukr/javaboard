package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "첫 화면에서 고른 배너 그룹의 자리. 표시 위치가 HOME_COLUMN일 때만 씁니다.")
public record BannerHomePlace(
        @NotNull(message = "첫 화면 배치가 없습니다.")
        @Schema(description = "자리를 고를 때 보던 첫 화면 배치(home.rows 모양). 그사이 바뀌었으면 거절합니다.", example = "recent\nfree | qna")
        String layout,
        @Min(value = 0, message = "첫 화면의 줄이 올바르지 않습니다.")
        @Schema(description = "그 배치의 몇째 줄 앞인지(0부터, 줄 수와 같으면 맨 아래)", example = "1")
        int row,
        @NotNull(message = "긴 배너인지 반 칸인지 고르세요.")
        Side side
) {
    /** The left half, as wide as both, or the right half. */
    public enum Side { LEFT, WIDE, RIGHT }
}
