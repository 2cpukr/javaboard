package com.javaboard.dto.editor;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "휴대폰에 먼저 보일 편집기 단추 저장 요청")
public record EditorPhoneToolsRequest(
        @NotNull(message = "먼저 보일 단추 목록을 보내세요(없으면 빈 목록).")
        @Size(max = 100, message = "먼저 보일 단추가 너무 많습니다.")
        @Schema(description = "먼저 보일 기능 이름(보이는 순서). 빠진 기능은 \"더보기\" 안에 나옵니다", example = "[\"image\", \"bold\", \"link\"]")
        List<@NotNull(message = "빈 값이 있습니다.") String> tools
) {
}
