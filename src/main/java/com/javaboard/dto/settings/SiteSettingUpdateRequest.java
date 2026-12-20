package com.javaboard.dto.settings;

import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Locale;

@Schema(description = "사이트 설정 값 수정 요청")
public record SiteSettingUpdateRequest(
        @NotBlank @Size(max = 100)
        @Schema(description = "값을 바꿀 설정 키(코드가 정의한 설정만). 앞뒤 공백을 제거하고 소문자로 변환합니다.", example = "point.enabled")
        String settingKey,
        @PlainText(multiline = true, message = "설정 값에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        @NotNull @Size(max = 10000)
        @Schema(description = "문자열로 저장할 설정 값. 빈 문자열을 허용합니다.", example = "false")
        String settingValue
) {
    public SiteSettingUpdateRequest {
        if (settingKey != null) {
            settingKey = settingKey.strip().toLowerCase(Locale.ROOT);
        }
    }
}
