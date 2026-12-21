package com.javaboard.dto.policy;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

@Schema(description = "약관·방침 게시 요청")
public record PolicyPublishRequest(
        @Schema(description = "시행일(yyyy-MM-dd, 사이트 시간대). 없거나 오늘 이전이면 바로 게시", example = "2027-01-01")
        LocalDate effectiveDate
) {
}
