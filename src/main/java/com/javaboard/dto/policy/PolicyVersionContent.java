package com.javaboard.dto.policy;

import io.swagger.v3.oas.annotations.media.Schema;

/** One version of a policy document with its text, for reading it. */
@Schema(description = "약관·방침 버전 본문")
public record PolicyVersionContent(
        @Schema(description = "문서 제목") String title,
        @Schema(description = "본문(일반 텍스트)") String content,
        @Schema(description = "시행 시작일(yyyy-MM-dd)") String from,
        @Schema(description = "시행 끝난 날(yyyy-MM-dd), 지금 공식본·예약이면 null") String until) {
}
