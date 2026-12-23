package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;

import com.javaboard.service.settings.SiteSettingDefinition;
import java.time.Instant;
import java.util.List;

@Schema(description = "사이트 설정 조회 응답")
public record SiteSettingResponse(
        @Schema(description = "설정 키", example = "point.enabled")
        String settingKey,
        @Schema(description = "문자열로 저장된 설정 값", example = "false")
        String settingValue,
        @Schema(description = "설정 값의 유형", example = "BOOLEAN")
        String valueType,
        @Schema(description = "설정 설명", example = "포인트 시스템 사용 여부")
        String description,
        @Schema(description = "마지막 수정 시각", example = "2026-12-02T00:00:00Z")
        Instant updatedAt,
        @Schema(description = "설정 화면의 그룹 id. 없으면 미분류", example = "1")
        Long groupId,
        @Schema(description = "그룹 안의 순서(0부터)", example = "0")
        int sortOrder,
        @Schema(description = "이 설정을 바꾸는 관리자 화면 주소. 없으면 설정 화면에서 바꿉니다.", example = "/admin/editor")
        String page,
        @Schema(description = "정해진 값 중 고르는 설정의 값과 이름(설정 화면은 라디오 버튼). 없으면 빈 목록")
        List<SiteSettingDefinition.Choice> choices
) {

    /** The value as the settings screen lists it: the name of what a number stands for (a collection picked as the first page). */
    public String shownValue() {
        return choices.stream().filter(choice -> choice.value().equals(settingValue) && choice.named())
                .map(SiteSettingDefinition.Choice::label).findFirst().orElse(settingValue);
    }
}
