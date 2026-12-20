package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "관리자 회원 정보 수정 창의 계정 부분(이메일 인증, 연동 SNS)")
public record AdminMemberAccountView(
        @Schema(description = "이메일 인증 여부", example = "true")
        boolean emailVerified,
        @Schema(description = "인증한 시각(서비스 시간대), 없으면 null", example = "2026-12-01 10:00")
        String emailVerifiedAt,
        @Schema(description = "비밀번호가 있는지(없으면 SNS로만 로그인)", example = "true")
        boolean hasPassword,
        @Schema(description = "쓰는 SNS마다 연동 여부, 그다음 꺼진 SNS의 남은 연동")
        List<SocialLinkView> links) {
}
