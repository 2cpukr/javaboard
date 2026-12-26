package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자의 회원 프로필 수정(부적절한 부분 지우기)")
public record AdminMemberProfileRequest(
        @Schema(description = "자기소개. null이면 그대로", example = "안녕하세요")
        String bio,
        @Schema(description = "서명. null이면 그대로", example = "좋은 하루 되세요")
        String signature,
        @Schema(description = "닉네임 아이콘을 지움", example = "false")
        boolean removeIcon,
        @Schema(description = "닉네임 아이콘 사용 금지(true면 지금 아이콘도 지움, false면 다시 올릴 수 있음). null이면 그대로", nullable = true)
        Boolean iconBanned,
        @Schema(description = "창을 열 때의 자기소개. 주면 그사이 다른 관리자가 바꾼 것을 또 바꿀 때 409", nullable = true)
        String bioBefore,
        @Schema(description = "창을 열 때의 서명(bioBefore와 같음)", nullable = true)
        String signatureBefore) {
}
