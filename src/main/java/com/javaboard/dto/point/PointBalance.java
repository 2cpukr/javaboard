package com.javaboard.dto.point;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "회원이 지금 가진 포인트")
public record PointBalance(@Schema(description = "보유 포인트(음수일 수 있음). 포인트를 줄 수 없는 회원이면 null", example = "10000", nullable = true) Long balance) {
}
