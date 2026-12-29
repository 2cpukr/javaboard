package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "설정 파일과 지금 설정의 다른 점")
public record SettingsFileComparison(
        @Schema(description = "파일을 내려받은 시각(사이트 시간대). 파일에 없으면 null", example = "2026-12-29 17:00") String savedAt,
        @Schema(description = "지금과 값이 달라 바꿀 수 있는 설정") List<Change> changes,
        @Schema(description = "지금과 다르지만 바꿀 수 없는 설정") List<Refused> refused
) {
    public record Change(String key, String name, @Schema(description = "지금 값") String now,
                         @Schema(description = "파일 값") String value,
                         @Schema(description = "이 값으로 바꾸면 생길 일") List<String> warnings) {
    }

    public record Refused(String key, @Schema(description = "바꿀 수 없는 이유") String reason) {
    }
}
