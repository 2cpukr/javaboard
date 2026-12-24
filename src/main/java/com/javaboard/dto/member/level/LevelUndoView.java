package com.javaboard.dto.member.level;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "가장 최근 레벨 변경을 되돌리면 바뀌는 것")
public record LevelUndoView(
        @Schema(description = "변경 번호") long id,
        @Schema(description = "지금 최고 레벨") int highest,
        @Schema(description = "되돌린 뒤 최고 레벨") int highestAfter,
        @Schema(description = "그 변경으로 회원이 바뀐 레벨") int to,
        @Schema(description = "원래 레벨로 돌아가는 회원 수") long members,
        @Schema(description = "함께 되돌리는 것(최고 레벨을 낮춘 경우)") List<String> restored,
        @Schema(description = "그 뒤에 따로 바뀌어 그대로 두는 것") List<String> left
) {
}
