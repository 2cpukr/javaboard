package com.javaboard.dto.settings;

import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

@Schema(description = "사이트 설정 수정 또는 등록 요청")
public record SiteSettingUpdateRequest(
        @NotBlank @Size(max = 100)
        @Pattern(regexp = "^[a-z0-9][a-z0-9._-]*$", message = "설정 키는 영문 또는 숫자로 시작하고 영문, 숫자, 점, 밑줄, 하이픈만 사용할 수 있습니다.")
        @Schema(description = "수정하거나 등록할 설정 키. 앞뒤 공백을 제거하고 소문자로 변환합니다.", example = "point.enabled")
        String settingKey,
        @PlainText(multiline = true, message = "설정 값에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        @NotNull @Size(max = 10000)
        @Schema(description = "문자열로 저장할 설정 값. 빈 문자열을 허용합니다.", example = "false")
        String settingValue,
        @NotBlank @Size(max = 20)
        @Pattern(regexp = "STRING|BOOLEAN|NUMBER|JSON", message = "지원하지 않는 설정 값 유형입니다.")
        @Schema(description = "설정 값의 유형", example = "BOOLEAN")
        String valueType,
        @PlainText(message = "설명에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Size(max = 255)
        @Schema(description = "설정 설명. 앞뒤 공백을 제거하며, 수정 시 생략하거나 비어 있으면 기존 설명을 유지합니다. 시스템 설정의 설명은 바뀌지 않습니다.", example = "포인트 시스템 사용 여부")
        String description,
        @Schema(description = "새로 등록할 때 넣을 설정 그룹 id(비우면 미분류). 수정에는 쓰지 않습니다(위치 변경 API 사용).", example = "1")
        Long groupId
) {
    /** A change of value (and type and description) without a group. */
    public SiteSettingUpdateRequest(String settingKey, String settingValue, String valueType, String description) {
        this(settingKey, settingValue, valueType, description, null);
    }

    public SiteSettingUpdateRequest {
        if (settingKey != null) {
            settingKey = settingKey.strip().toLowerCase(Locale.ROOT);
        }
        if (description != null) {
            description = description.strip();
            if (description.isEmpty()) {
                description = null;
            }
        }
    }
}
