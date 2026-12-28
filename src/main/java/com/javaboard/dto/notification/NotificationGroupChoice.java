package com.javaboard.dto.notification;

import com.javaboard.domain.notification.NotificationGroup;
import io.swagger.v3.oas.annotations.media.Schema;

/** One kind of notifications as a member's settings offer it. */
@Schema(description = "알려 줄 알림 종류 하나")
public record NotificationGroupChoice(
        @Schema(description = "켜고 끌 때 보내는 이름") NotificationGroup id,
        String label,
        @Schema(description = "무엇을 알리는지") String description,
        @Schema(description = "로그인 창과 앱 푸시로 알려 줌") boolean on,
        @Schema(description = "회원이 끌 수 있는지") boolean choosable) {
}
