package com.javaboard.dto.editor;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "웹편집기 허용 기능 저장 요청")
public record EditorPolicyRequest(
        @NotNull(message = "허용할 기능 목록을 보내세요(없으면 빈 목록).")
        @Size(max = 100, message = "허용할 기능이 너무 많습니다.")
        @Schema(description = "허용할 기능 이름. 빠진 기능은 금지되어 새 글에서 지워지고 이미 쓴 글에서도 보이지 않습니다", example = "[\"bold\", \"image\", \"youtube\"]")
        List<String> allowed,
        @Schema(description = "사진 한 장의 최대 크기(MB, 1~100). 없으면 그대로 둡니다", example = "20")
        Integer imageMaxMb
) {
}
