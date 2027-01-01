package com.javaboard.dto.analytics;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GoogleAnalyticsPropertyRequest(
        @NotBlank(message = "볼 사이트를 고르세요.") @Size(max = 100, message = "속성 ID는 숫자로만 된 값입니다.") String propertyId) {
}
