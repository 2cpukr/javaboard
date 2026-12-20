package com.javaboard.dto.member.level;

import com.javaboard.dto.common.PlainText;
import com.javaboard.dto.common.Codes;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.javaboard.service.storage.PublicImageStore;

@Schema(description = "회원 레벨 이름·아이콘 변경 요청")
public record MemberLevelRequest(
        @PlainText(message = "이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @NotBlank(message = "이름을 입력하세요.") @Size(max = 30, message = "이름은 30자 이하여야 합니다.")
        String name,
        @Schema(description = "POST /api/admin/member-levels/icons 가 준 이름. 없으면 아이콘 없음.")
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = "아이콘을 다시 올려 주세요.")
        String iconFile
) {
    public MemberLevelRequest {
        name = name == null ? null : name.strip();
        iconFile = Codes.optional(iconFile);
    }
}
