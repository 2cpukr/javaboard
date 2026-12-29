package com.javaboard.dto.restriction;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "이용 제한 저장")
public record SiteRestrictionRequest(
        @Schema(description = "회원가입 중단(아이디, SNS, 앱)") boolean signupClosed,
        @Schema(description = "읽기 전용") boolean readOnly,
        @Schema(description = "회원 로그인 막기. 켜면 회원가입도 막힘") boolean memberSignInClosed,
        @Schema(description = "회원에게 보일 안내 글(300자까지)") String notice,
        @Schema(description = "끝나는 때(서비스 시간대). 비우면 안내하지 않음", example = "2027-01-10T18:00") String endsAt,
        @Schema(description = "끝나는 때가 되면 저절로 풀기") boolean opensItself) {

    public SiteRestrictionRequest {
        notice = notice == null ? "" : notice;
        endsAt = endsAt == null ? "" : endsAt.strip();
    }
}
