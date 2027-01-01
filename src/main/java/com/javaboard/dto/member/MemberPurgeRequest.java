package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "탈퇴 회원 완전 삭제의 확인")
public record MemberPurgeRequest(
        @Schema(description = "그 회원의 아이디 전체(목록에는 가려 보임)", example = "member01", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "회원 아이디 전체를 입력하세요.") String username) {
}
