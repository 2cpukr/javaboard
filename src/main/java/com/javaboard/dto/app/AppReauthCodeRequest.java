package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The code mailed for confirming who you are once more (본인 재확인). */
@Schema(description = "본인 확인 코드")
public record AppReauthCodeRequest(
        @Schema(description = "메일로 받은 확인 코드(8자, 대소문자·공백·하이픈 무시)")
        @NotBlank(message = "확인 코드를 입력하세요.") @Size(max = 20) String code) {
}
