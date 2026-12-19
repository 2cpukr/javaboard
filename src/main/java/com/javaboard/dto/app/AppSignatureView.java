package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** The member's own signature in the app, as the member page's form shows it. */
@Schema(description = "내 서명")
public record AppSignatureView(
        @Schema(description = "서명(일반 텍스트, 주소는 보일 때 링크), 안 썼으면 빈 문자열") String signature,
        @Schema(description = "최대 글자 수(사이트 설정 member.signature_max_length)", example = "200") int maxLength) {
}
