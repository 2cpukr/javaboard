package com.javaboard.dto.banner;

import com.javaboard.domain.banner.BannerSpot;
import com.javaboard.dto.common.Codes;
import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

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
        @NotEmpty(message = "표시 위치를 하나 이상 고르세요.")
        @Schema(description = "표시 위치(여러 곳 가능). 위치와 화면(PC, PHONE, APP)을 함께 쓰고, 화면을 빼면 그 위치가 있는 모든 화면", example = "[\"HOME_TOP:PC\", \"BOARD_TOP:PHONE\", \"COMMENTS_BOTTOM\"]")
        Set<@NotNull(message = "표시 위치가 올바르지 않습니다.") BannerSpot> slots,
        @NotNull(message = "정렬 순서를 입력하세요.") @Min(value = 0, message = "정렬 순서는 0~9999여야 합니다.")
        @Max(value = 9999, message = "정렬 순서는 0~9999여야 합니다.")
        @Schema(description = "같은 위치에서 작을수록 먼저", example = "0")
        Integer sortOrder,
        @Schema(description = "false면 이 그룹의 배너를 보이지 않습니다. 없으면 true.", example = "true")
        Boolean active,
        @Valid
        @Schema(description = "첫 화면 상자 사이에서 더하거나 뺀 자리(사이트 설정 home.rows에 적음). 없으면 첫 화면 배치를 그대로 둡니다.")
        BannerHomePlaces homePlaces,
        @Schema(description = "수정할 때, 입력 창을 채운 그룹의 revision. 그사이 그룹이 바뀌었으면 409. 없으면 확인하지 않습니다.")
        String revision
) {
    public BannerGroupRequest {
        code = Codes.normalize(Codes.optional(code));
        name = name == null ? null : name.strip();
        description = Codes.optional(description);
        active = active == null || active;
    }
}
