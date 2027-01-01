package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "회원에게 새 SNS 연결 메일을 보낼 수 있는지와 아직 쓸 수 있는 메일")
public record AdminSocialMailView(
        @Schema(description = "보낼 수 없는 까닭, 보낼 수 있으면 null", example = "메일 서버가 설정되지 않아 보낼 수 없습니다.")
        String problem,
        @Schema(description = "그 메일로 연결할 SNS, 없으면 null", example = "naver")
        String provider,
        @Schema(description = "보낸 메일의 주소(일부를 가림), 없으면 null", example = "ne******@example.com")
        String email,
        @Schema(description = "그 메일의 링크를 쓸 수 있는 시각(서비스 시간대), 없으면 null", example = "2027-01-03 07:20")
        String until) {
}
