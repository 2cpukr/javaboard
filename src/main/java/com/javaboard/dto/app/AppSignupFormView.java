package com.javaboard.dto.app;

import com.javaboard.dto.member.MarketingChannelView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * What the app's sign-up screen asks, as the web's sign-up form does: the agreements (required ones, then the optional
 * ones administrators switched on) and, with the marketing consent, the ways to receive it.
 */
@Schema(description = "앱 가입 화면: 물을 약관과 마케팅 받을 방법")
public record AppSignupFormView(
        @Schema(description = "약관(필수 먼저, 그다음 관리자가 켠 선택 동의). 필수 terms → agreeTerms, collection → agreeCollection, "
                + "선택은 optionalConsents에 id") List<Consent> consents,
        @Schema(description = "마케팅 정보를 받을 방법(관리자가 쓰는 것만). 마케팅(marketing)에 동의하면 channels에 하나 이상")
        List<MarketingChannelView> channels,
        @Schema(description = "개인정보처리방침 웹 주소(사이트 기준 경로)", example = "/policies/privacy") String privacyUrl) {

    @Schema(description = "가입 때 묻는 약관 하나")
    public record Consent(
            @Schema(example = "terms") String id,
            @Schema(example = "이용약관") String title,
            @Schema(description = "필수(동의해야 가입)") boolean required,
            @Schema(description = "약관 웹 주소(사이트 기준 경로)", example = "/policies/terms") String url) {
    }
}
