package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

@Schema(description = "관리자 회원 정보 수정 창의 계정 부분(이메일 인증, 연동 SNS)")
public record AdminMemberAccountView(
        @Schema(description = "이메일 인증 여부", example = "true")
        boolean emailVerified,
        @Schema(description = "인증한 시각(서비스 시간대), 없으면 null", example = "2026-12-01 10:00")
        String emailVerifiedAt,
        @Schema(description = "비밀번호가 있는지(없으면 SNS로만 로그인)", example = "true")
        boolean hasPassword,
        @Schema(description = "회원이 이메일로 비밀번호 찾기를 할 수 있는지(인증한 이메일, 정상 회원, 메일 설정)", example = "true")
        boolean canResetPassword,
        @Schema(description = "쓰는 SNS마다 연동 여부, 그다음 꺼진 SNS의 남은 연동")
        List<SocialLinkView> links,
        @Schema(description = "회원이 그 SNS에서 연결을 끊었지만 연동을 남겨 둔 SNS와 끊은 날", example = "{\"naver\": \"2027-01-01\"}")
        Map<String, String> disconnected,
        @Schema(description = "새 SNS 연결 메일을 보낼 수 있는지와 아직 쓸 수 있는 메일")
        AdminSocialMailView socialMail) {
}
