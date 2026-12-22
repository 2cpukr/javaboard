package com.javaboard.dto.board;

import com.javaboard.domain.board.BoardCategory;
import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A category as the board dialog saves it: an {@code id} keeps that one (its posts with it), without one it is new. */
@Schema(description = "저장할 카테고리")
public record CategoryRequest(
        @Schema(description = "이미 있는 카테고리의 id. 없으면 새로 만듭니다.", example = "3") Long id,
        @NotBlank(message = "카테고리 이름을 입력하세요.")
        @Size(max = BoardCategory.MAX_NAME, message = "카테고리 이름은 30자 이하여야 합니다.")
        @PlainText(message = "카테고리 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(example = "서버") String name) {

    public CategoryRequest {
        name = name == null ? null : name.strip();
    }
}
