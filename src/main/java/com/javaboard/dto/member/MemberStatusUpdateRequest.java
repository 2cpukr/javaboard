package com.javaboard.dto.member;

import com.javaboard.domain.member.MemberSuspension;
import com.javaboard.dto.common.Codes;
import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(description = "회원 상태 변경 요청")
public record MemberStatusUpdateRequest(
        @NotNull @Pattern(regexp = "ACTIVE|BLOCKED", message = "상태는 ACTIVE 또는 BLOCKED만 지정할 수 있습니다.")
        @Schema(example = "BLOCKED", allowableValues = {"ACTIVE", "BLOCKED"})
        String status,
        @Size(max = MemberSuspension.REASON_LENGTH, message = "이유는 255자 이하여야 합니다.")
        @PlainText(message = "이유에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(description = "차단하는 이유(BLOCKED일 때 필수). 관리자에게만 보이고 차단을 풀면 지웁니다.", example = "광고 글 반복")
        String reason,
        @Schema(description = "이 날짜(서비스 시간대)가 끝날 때까지 차단. BLOCKED면 이 값과 noEnd 중 하나는 꼭 있어야 합니다.", example = "2026-12-30")
        LocalDate expiresOn,
        @Schema(description = "끝나는 날 없이 계속 차단", example = "false")
        Boolean noEnd
) {
    public MemberStatusUpdateRequest {
        reason = Codes.optional(reason);
        noEnd = Boolean.TRUE.equals(noEnd);
    }
}
