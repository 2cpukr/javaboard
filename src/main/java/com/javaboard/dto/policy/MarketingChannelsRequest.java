package com.javaboard.dto.policy;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "마케팅 정보를 받을 방법 중 사이트가 쓸 것 변경 요청")
public record MarketingChannelsRequest(
        @NotEmpty(message = "받을 방법을 하나 이상 고르세요.")
        @Size(max = 10, message = "받을 방법이 너무 많습니다.")
        @Schema(description = "쓸 방법(email, sms, notification, message)", example = "[\"notification\", \"message\"]")
        List<String> channels
) {
}
