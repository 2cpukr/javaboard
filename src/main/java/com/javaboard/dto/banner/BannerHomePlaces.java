package com.javaboard.dto.banner;

import com.javaboard.domain.banner.BannerScreen;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "첫 화면 상자 사이에서 배너 그룹이 나올 자리를 더하거나 뺀 것. 표시 위치에 HOME_COLUMN이 있을 때만 씁니다.")
public record BannerHomePlaces(
        @NotNull(message = "첫 화면 배치가 없습니다.")
        @Schema(description = "자리를 고를 때 보던 첫 화면 배치(home.rows 모양). 그사이 바뀌었으면 거절합니다.", example = "recent\nfree | qna")
        String layout,
        @Size(max = MAX, message = "첫 화면 상자 사이는 한 번에 " + MAX + "곳까지 고를 수 있습니다.")
        @Schema(description = "더할 자리")
        List<@Valid @NotNull Place> added,
        @Size(max = MAX, message = "첫 화면 상자 사이는 한 번에 " + MAX + "곳까지 뺄 수 있습니다.")
        @Schema(description = "뺄 자리(그 배치에 이 그룹이 있는 줄)")
        List<@Valid @NotNull Place> removed
) {
    static final int MAX = 30;

    public BannerHomePlaces {
        added = added == null ? List.of() : added;
        removed = removed == null ? List.of() : removed;
    }

    /** One place on the page. */
    public record Place(
            @Min(value = 0, message = "첫 화면의 줄이 올바르지 않습니다.") @Max(value = 9999, message = "첫 화면의 줄이 올바르지 않습니다.")
            @Schema(description = "그 배치의 몇째 줄인지(0부터). 더할 때는 그 줄 앞이고, 줄 수와 같으면 맨 아래", example = "1")
            int row,
            @NotNull(message = "긴 배너인지 반 칸인지 고르세요.")
            Side side,
            @Schema(description = "PC(PC 웹)나 PHONE(모바일웹) 한쪽만일 때. 없으면 둘 다", example = "PC")
            BannerScreen screen
    ) {
    }

    /** The left half, as wide as both, or the right half. */
    public enum Side { LEFT, WIDE, RIGHT }
}
