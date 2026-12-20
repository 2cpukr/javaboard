package com.javaboard.dto.point;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * A board's points: whether the board uses them and the points for each action (negative = the member pays; a
 * negative read is refused when the member has too few). Deleting gives its points only when the author deletes.
 */
@Schema(description = "게시판 포인트")
public record BoardPointRules(
        @Schema(description = "이 게시판에서 포인트 사용") boolean enabled,
        @Schema(description = "글쓰기") @Min(-LIMIT) @Max(LIMIT) int write,
        @Schema(description = "글 읽기") @Min(-LIMIT) @Max(LIMIT) int read,
        @Schema(description = "댓글 쓰기") @Min(-LIMIT) @Max(LIMIT) int comment,
        @Schema(description = "글 삭제(작성자가 삭제할 때)") @Min(-LIMIT) @Max(LIMIT) int articleDelete,
        @Schema(description = "댓글 삭제(작성자가 삭제할 때)") @Min(-LIMIT) @Max(LIMIT) int commentDelete,
        @Schema(description = "추천 받기(다른 회원이 추천할 때마다 글쓴이에게, 취소하면 회수)") @Min(0) @Max(LIMIT) int recommended) {

    public static final int LIMIT = 100_000;
    public static final BoardPointRules NONE = new BoardPointRules(false, 0, 0, 0, 0, 0, 0);
}
