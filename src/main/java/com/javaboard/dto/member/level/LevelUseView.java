package com.javaboard.dto.member.level;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "최고 레벨을 낮추면 없어지는 레벨을 쓰는 곳 하나")
public record LevelUseView(
        @Schema(description = "옮길 레벨을 보낼 때 쓰는 키", example = "member:9") String key,
        @Schema(description = "이름", example = "레벨 9 회원 12명") String label,
        @Schema(description = "작은 글씨 설명(없으면 null)") String detail,
        @Schema(description = "지금 쓰는 레벨") int level,
        @Schema(description = "그 레벨의 회원 수(회원이 아니라 '레벨 n 이상'을 쓰는 곳이면 0)") long members
) {
}
