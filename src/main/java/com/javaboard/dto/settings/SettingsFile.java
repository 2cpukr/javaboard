package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

@Schema(description = "내려받은 사이트 설정 파일. 비밀 값과 약관·방침 본문은 들어 있지 않습니다.")
public record SettingsFile(
        @Schema(description = "이 파일임을 나타내는 고정 값", example = SettingsFile.FORMAT) String format,
        @Schema(description = "내려받은 시각(UTC)", example = "2026-12-29T08:00:00Z") String savedAt,
        @Schema(description = "설정 키와 값") Map<String, String> settings
) {
    public static final String FORMAT = "javaboard-site-settings";
}
