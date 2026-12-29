package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

@Schema(description = "설정 파일을 적용하는 요청. 비교할 때와 같은 파일과 게시판")
public record SettingsFileApplyRequest(
        @NotNull SettingsFile file,
        Map<@NotNull Long, @NotNull Integer> boards,
        @NotNull @Schema(description = "비교할 때 받은 확인 값. 그 사이 사이트가 바뀌었으면 409") String seen
) {
    public SettingsFileApplyRequest {
        boards = boards == null ? Map.of() : boards;
    }
}
