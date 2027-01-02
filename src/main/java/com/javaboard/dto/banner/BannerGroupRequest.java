package com.javaboard.dto.banner;

import com.javaboard.domain.banner.BannerSpot;
import com.javaboard.dto.common.Codes;
import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.Set;

@Schema(description = "배너 그룹 등록·수정 요청. 코드는 비우면 저절로 정하고, 등록할 때만 쓰며 이후 바꿀 수 없습니다(수정 때는 무시).")
public record BannerGroupRequest(
        @Pattern(regexp = Codes.PATTERN, message = Codes.MESSAGE)
        @Schema(description = "그룹 코드. 비우면 위치 이름으로 정합니다. 앞뒤 공백을 지우고 소문자로 바꿉니다.", example = "main_top")
        String code,
        @NotBlank(message = "그룹 이름을 입력하세요.") @Size(max = 100, message = "그룹 이름은 100자 이하여야 합니다.")
        @PlainText(message = "그룹 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(example = "메인 상단 광고")
        String name,
        @Size(max = 255, message = "설명은 255자 이하여야 합니다.")
        @PlainText(message = "설명에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        String description,
        @NotNull(message = "표시 위치를 하나 이상 고르세요.")
        @Schema(description = "표시 위치(여러 곳 가능, 같은 때에 다른 그룹이 쓰는 자리는 409). 등록할 때는 하나 이상이고, 수정할 때 비우면 이 그룹의 배너는 어디에도 나오지 않습니다. 위치와 화면(PC, PHONE, APP)을 함께 쓰고, 화면을 빼면 그 위치가 있는 모든 화면", example = "[\"HOME_TOP:PC\", \"BOARD_TOP:PHONE\", \"COMMENTS_BOTTOM\"]")
        Set<@NotNull(message = "표시 위치가 올바르지 않습니다.") BannerSpot> slots,
        @Schema(description = "false면 이 그룹의 배너를 보이지 않습니다. 없으면 true.", example = "true")
        Boolean active,
        @Schema(description = "이 그룹의 배너가 나오기 시작하는 때(서비스 시간대, 없으면 바로). 배너마다의 기간은 이 안에서 지킵니다.", example = "2026-12-01T00:00")
        LocalDateTime startsAt,
        @Schema(description = "끝나는 때(서비스 시간대, 이 시각부터 안 보임, 없으면 끌 때까지)", example = "2026-12-31T00:00")
        LocalDateTime endsAt,
        @Valid
        @Schema(description = "첫 화면 상자 사이에서 더하거나 뺀 자리(사이트 설정 home.rows에 적음). 없으면 첫 화면 배치를 그대로 둡니다.")
        BannerHomePlaces homePlaces,
        @Schema(description = "수정할 때, 입력 창을 채운 그룹의 revision. 그사이 그룹이 바뀌었으면 409. 없으면 확인하지 않습니다.")
        String revision,
        @Schema(description = "등록할 때, 복사할 그룹의 id. 그 그룹의 배너도 이 그룹에 복사합니다(기간이 끝난 배너와 돈 받은 광고는 빼고). 돈 받은 광고는 이 그룹이 나오고 그 그룹이 나오지 않게 될 때 옮겨 옵니다.")
        Long copyOf
) {
    public BannerGroupRequest {
        code = Codes.normalize(Codes.optional(code));
        name = name == null ? null : name.strip();
        description = Codes.optional(description);
        active = active == null || active;
    }
}
