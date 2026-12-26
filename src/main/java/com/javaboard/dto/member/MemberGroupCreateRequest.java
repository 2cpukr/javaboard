package com.javaboard.dto.member;

import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

@Schema(description = "회원그룹 등록 요청. 코드는 등록 후 바꿀 수 없습니다.")
public record MemberGroupCreateRequest(
        @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,49}$",
                message = "그룹 코드는 영문 대문자로 시작하고, 영문 대문자·숫자·밑줄로 2~50자여야 합니다.")
        @Schema(description = "그룹 코드. 앞뒤 공백을 제거하고 대문자로 변환합니다. 비우면 GROUP_<번호>로 정합니다.", nullable = true, example = "COMPANY")
        String code,
        @PlainText(message = "그룹 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @NotBlank @Size(max = 100, message = "그룹 이름은 100자 이하여야 합니다.")
        @Schema(example = "기업회원")
        String name,
        @PlainText(message = "설명에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Size(max = 255, message = "설명은 255자 이하여야 합니다.")
        @Schema(example = "사업자 회원")
        String description
) {
    public MemberGroupCreateRequest {
        if (code != null) {
            code = code.isBlank() ? null : code.strip().toUpperCase(Locale.ROOT);
        }
        if (name != null) {
            name = name.strip();
        }
        description = description == null || description.isBlank() ? null : description.strip();
    }
}
