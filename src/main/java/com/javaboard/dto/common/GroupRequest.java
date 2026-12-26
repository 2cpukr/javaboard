package com.javaboard.dto.common;

import com.javaboard.domain.common.OrderedGroup;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Makes or renames a group on an admin screen ({@code name}), or moves it one place ({@code direction}) or to a place ({@code position}). */
@Schema(description = "그룹 만들기·이름 바꾸기(name) 또는 한 칸 이동(direction)·원하는 자리로 이동(position)")
public record GroupRequest(
        @PlainText(message = "그룹 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Size(max = OrderedGroup.NAME_MAX, message = "그룹 이름은 50자 이하로 입력하세요.")
        @Schema(description = "그룹 이름. 앞뒤 공백을 제거합니다.", example = "사이트")
        String name,
        @Schema(description = "한 칸 위(UP) 또는 아래(DOWN)", example = "DOWN")
        MoveDirection direction,
        @PositiveOrZero(message = "그룹 순서는 0 이상이어야 합니다.")
        @Schema(description = "옮길 자리(맨 앞이 0)", example = "0")
        Integer position
) {
    public GroupRequest {
        name = name == null || name.isBlank() ? null : name.strip();
    }
}
