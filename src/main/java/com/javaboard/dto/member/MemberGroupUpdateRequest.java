package com.javaboard.dto.member;

import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "회원그룹 수정 요청. 코드는 바꿀 수 없습니다.")
public record MemberGroupUpdateRequest(
        @PlainText(message = "그룹 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @NotBlank @Size(max = 100, message = "그룹 이름은 100자 이하여야 합니다.")
        @Schema(example = "기업회원")
        String name,
        @PlainText(message = "설명에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Size(max = 255, message = "설명은 255자 이하여야 합니다.")
        @Schema(example = "사업자 회원")
        String description,
        @NotNull
        @Schema(description = "false면 비활성. 비활성 그룹은 새로 부여할 수 없고, 이미 가진 회원은 그대로 유지합니다.", example = "true")
        Boolean active
) {
    public MemberGroupUpdateRequest {
        if (name != null) {
            name = name.strip();
        }
        description = description == null || description.isBlank() ? null : description.strip();
    }
}
