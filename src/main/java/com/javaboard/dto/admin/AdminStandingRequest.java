package com.javaboard.dto.admin;

import com.javaboard.domain.security.AdminRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "관리자 역할·활성 바꾸기(등록 관리자와 최고 관리자, 본인 말고). 지정 관리자는 해제·지정으로 바꿉니다.")
public record AdminStandingRequest(
        @NotNull(message = "역할을 고르세요.")
        @Schema(description = "ADMIN(관리자, 회원 겸용) 또는 SUPER_ADMIN(최고 관리자, 관리자 전용)", example = "ADMIN")
        AdminRole role,
        @NotNull(message = "활성 여부를 정하세요.")
        @Schema(description = "false면 관리자 화면에 로그인할 수 없고 열린 관리자 화면도 다음 요청에서 끝납니다", example = "true")
        Boolean active
) {
}
