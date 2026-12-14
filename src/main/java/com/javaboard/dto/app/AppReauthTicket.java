package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** A confirmation once more (본인 재확인) for the app's next sensitive request. */
@Schema(description = "본인 재확인 티켓")
public record AppReauthTicket(
        @Schema(description = "내 정보 수정·탈퇴 요청의 reauthTicket에 넣을 값(한 번)") String reauthTicket,
        @Schema(description = "남은 시간(초)") long expiresInSeconds) {
}
