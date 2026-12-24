package com.javaboard.dto.point;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자 포인트 지급 결과")
public record PointGrantResult(@Schema(description = "요청에 적은 닉네임이나 아이디(회원 번호로 요청했으면 가린 아이디)") String username,
                               @Schema(description = "지급한 포인트") long points,
                               @Schema(description = "지급 후 보유 포인트") long balance) {
}
