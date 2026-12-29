package com.javaboard.dto.settings;

import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@Schema(description = "설정 파일에서 고른 설정을 바꾸는 요청")
public record SettingsFileApplyRequest(@NotEmpty List<@NotNull @Valid Item> settings) {

    public record Item(
            @NotNull String key,
            @PlainText(multiline = true, message = "설정 값에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
            @NotNull(message = "값이 없습니다.") String value,
            @NotNull @Schema(description = "화면에 보인 지금 값. 그사이 바뀌었으면 409") String now) {
    }
}
