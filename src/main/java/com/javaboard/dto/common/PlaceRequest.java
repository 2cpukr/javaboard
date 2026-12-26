package com.javaboard.dto.common;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Moves an item one place in its group ({@code direction}), or else into a group ({@code groupId}, null = none) in front
 * of another item there ({@code before}, null = last).
 */
@Schema(description = "위치 변경: direction이 있으면 그룹 안에서 한 칸 이동, 없으면 groupId 그룹(null이면 그룹 없음)의 before 앞으로, before가 없으면 끝으로 이동")
public record PlaceRequest(
        @Schema(description = "옮길 그룹 id. 비우면 그룹 없음(미분류)", example = "2")
        Long groupId,
        @Schema(description = "그룹 안에서 한 칸 위(UP) 또는 아래(DOWN)", example = "UP")
        MoveDirection direction,
        @Schema(description = "그 그룹에서 바로 뒤에 올 항목의 키. 비우면 그룹의 끝", example = "banners")
        String before
) {
}
