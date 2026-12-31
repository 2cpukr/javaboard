package com.javaboard.dto.analytics;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GoogleAnalyticsPropertyRequest(
        @NotBlank(message = "속성 ID를 넣으세요.") @Size(max = 100, message = "속성 ID는 숫자로만 된 값입니다.") String propertyId) {
}
