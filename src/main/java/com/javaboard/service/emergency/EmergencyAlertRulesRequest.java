package com.javaboard.service.emergency;

import jakarta.validation.constraints.NotNull;

/** The 스로틀링 급증 rules ("기간 횟수" lines) and how long before the same rule is sent again (minutes). */
public record EmergencyAlertRulesRequest(@NotNull(message = "조건을 입력하세요.") String rules, int repeatMinutes) {
}
