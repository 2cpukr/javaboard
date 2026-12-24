package com.javaboard.dto.point;

import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Points an administrator gives one member (negative: takes them), with the reason the member sees. */
@Schema(description = "관리자 포인트 지급")
public record PointGrantRequest(
        @Schema(description = "받을 회원의 닉네임이나 아이디(비우면 회원 번호로)", example = "member1") String username,
        @Schema(description = "아이디 대신 회원 번호. 이때 결과의 아이디는 가려집니다", example = "1") Long memberId,
        @Schema(description = "포인트(음수는 차감)", example = "100")
        @NotNull(message = "포인트를 입력하세요.") @Min(value = -LIMIT, message = "포인트는 -1000000~1000000 사이여야 합니다.")
        @Max(value = LIMIT, message = "포인트는 -1000000~1000000 사이여야 합니다.") Long points,
        @PlainText(message = "사유에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(description = "사유(회원에게 보입니다)", example = "가입 1주년 축하")
        @NotBlank(message = "사유를 입력하세요.") @Size(max = 100, message = "사유는 100자 이하로 입력하세요.") String reason) {

    public static final long LIMIT = 1_000_000;
}
