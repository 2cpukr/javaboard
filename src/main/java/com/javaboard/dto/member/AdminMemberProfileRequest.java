package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자의 회원 프로필 수정(부적절한 부분 지우기)")
public record AdminMemberProfileRequest(
        @Schema(description = "자기소개. null이면 그대로", example = "안녕하세요")
        String bio,
        @Schema(description = "서명. null이면 그대로", example = "좋은 하루 되세요")
        String signature,
        @Schema(description = "닉네임 아이콘을 지움", example = "false")
        boolean removeIcon) {
}
