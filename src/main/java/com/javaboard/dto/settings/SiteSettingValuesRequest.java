package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "여러 사이트 설정 값을 한 번에 저장하는 요청")
public record SiteSettingValuesRequest(
        @NotEmpty @Size(max = 500)
        @Schema(description = "바꿀 설정과 값. 하나라도 저장할 수 없으면 모두 저장하지 않습니다.")
        List<@NotNull @Valid SiteSettingUpdateRequest> settings
) {
}
