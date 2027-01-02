package com.javaboard.dto.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.EmailField;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "새 SNS 연결 메일을 받을 주소")
public record AdminSocialMailRequest(
        @Schema(description = "회원이 지금 쓰는 이메일", example = "member@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
        @EmailField String email) {

    public AdminSocialMailRequest {
        email = AccountRules.normalizeEmail(email);
    }
}
