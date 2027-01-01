package com.javaboard.service.emergency;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.EmailField;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** A recipient as the 긴급 알림 screen sends it: the mail address and the alert kinds checked. */
public record EmergencyRecipientRequest(
        @EmailField
        String email,
        @NotNull(message = "받을 알림을 고르세요.") @Size(max = 20, message = "받을 알림이 너무 많습니다.")
        List<String> kinds) {

    public EmergencyRecipientRequest {
        email = AccountRules.normalizeEmail(email);
    }
}
