package com.javaboard.dto.point;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자 포인트 지급 결과")
public record PointGrantResult(@Schema(description = "받은 회원의 닉네임(회원 번호로 요청했으면 가린 닉네임)") String nickname,
                               @Schema(description = "지급한 포인트") long points,
                               @Schema(description = "지급 후 보유 포인트") long balance) {
}
