package com.javaboard.dto.member.level;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

@Schema(description = "최고 레벨 변경 요청")
public record HighestLevelRequest(
        @NotNull(message = "최고 레벨을 입력하세요.") @Min(value = 2, message = "최고 레벨은 2~100이어야 합니다.")
        @Max(value = 100, message = "최고 레벨은 2~100이어야 합니다.")
        Integer highest,
        @Schema(description = "낮출 때: 없어지는 레벨을 쓰는 곳마다 옮길 레벨(2~새 최고 레벨). 키는 /highest/{highest}/uses가 준 key")
        Map<String, Integer> moves
) {
}
