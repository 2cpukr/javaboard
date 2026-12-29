package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

@Schema(description = "설정 파일을 지금 사이트와 비교하는 요청")
public record SettingsFileCompareRequest(
        @NotNull SettingsFile file,
        @Schema(description = "설정을 넣을 이 사이트의 게시판 번호와 파일의 게시판 번호(0부터). 없으면 게시판은 바꾸지 않습니다.")
        Map<@NotNull Long, @NotNull Integer> boards
) {
    public SettingsFileCompareRequest {
        boards = boards == null ? Map.of() : boards;
    }
}
