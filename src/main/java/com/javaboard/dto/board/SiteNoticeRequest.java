package com.javaboard.dto.board;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Whether a first post is a site-wide notice (전체 공지, administrators' notice API) and from when until when; the
 * answer has the same shape.
 */
public record SiteNoticeRequest(
        @NotNull(message = "전체 공지 여부를 정하세요.") @Schema(description = "전체 공지로 정하면 true, 해제하면 false") Boolean siteNotice,
        @Schema(description = "시작 일시(서비스 시간대 yyyy-MM-ddTHH:mm), 비우면 바로") String startsAt,
        @Schema(description = "끝 일시(서비스 시간대 yyyy-MM-ddTHH:mm), 비우면 내릴 때까지") String endsAt) {
}
