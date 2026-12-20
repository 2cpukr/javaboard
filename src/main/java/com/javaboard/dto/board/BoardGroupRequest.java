package com.javaboard.dto.board;

import com.javaboard.dto.common.PlainText;
import com.javaboard.dto.common.Codes;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "게시판 그룹 등록·수정 요청. 코드는 등록할 때만 쓰고 이후 바꿀 수 없습니다(수정 때는 무시).")
public record BoardGroupRequest(
        @Pattern(regexp = Codes.PATTERN, message = Codes.MESSAGE)
        @Schema(description = "그룹 코드(등록 때 필수). 앞뒤 공백을 지우고 소문자로 바꿉니다.", example = "community")
        String code,
        @PlainText(message = "그룹 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @NotBlank(message = "그룹 이름을 입력하세요.") @Size(max = 100, message = "그룹 이름은 100자 이하여야 합니다.")
        @Schema(example = "커뮤니티")
        String name,
        @NotNull(message = "정렬 순서를 입력하세요.") @Min(value = 0, message = "정렬 순서는 0~9999여야 합니다.")
        @Max(value = 9999, message = "정렬 순서는 0~9999여야 합니다.")
        @Schema(description = "작을수록 먼저", example = "0")
        Integer sortOrder,
        @Schema(description = "false면 이 그룹의 게시판을 화면에 보이지 않습니다. 없으면 true.", example = "true")
        Boolean active
) {
    public BoardGroupRequest {
        code = Codes.normalize(code);
        name = name == null ? null : name.strip();
        active = active == null || active;
    }
}
