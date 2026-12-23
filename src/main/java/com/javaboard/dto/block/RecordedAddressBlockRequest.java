package com.javaboard.dto.block;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "IP를 가린 기록 화면의 한 줄로 IP 차단")
public record RecordedAddressBlockRequest(
        @Schema(description = "기록 화면의 관리자 메뉴", example = "error-logs") @NotBlank(message = "기록 화면이 없습니다.") String menu,
        @Schema(description = "그 화면의 줄 번호", example = "1") @NotNull(message = "기록 번호가 없습니다.") Long id) {
}
