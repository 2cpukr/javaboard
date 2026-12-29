package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Schema(description = "내려받은 설정 파일. 고른 것만 들어 있고, 비밀 값과 약관·방침 본문은 들어 있지 않습니다.")
public record SettingsFile(
        @Schema(description = "이 파일임을 나타내는 고정 값", example = SettingsFile.FORMAT) String format,
        @Schema(description = "내려받은 시각(UTC)", example = "2026-12-29T08:00:00Z") String savedAt,
        @Schema(description = "설정 키와 값") Map<String, String> settings,
        @Schema(description = "설정 값이 아닌 것: 그룹·메뉴 배치, 차단 목록") Map<String, JsonNode> parts
) {
    public static final String FORMAT = "javaboard-site-settings";

    public SettingsFile {
        settings = settings == null ? Map.of() : settings;
        parts = parts == null ? Map.of() : parts;
    }
}
