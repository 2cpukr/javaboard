package com.javaboard.dto.app;

import com.javaboard.dto.member.MarketingChannelView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * What the app's sign-up screen asks, as the web's sign-up form does: what may be typed in each box, the agreements
 * (required ones, then the optional ones administrators switched on) and, with the marketing consent, the ways to
 * receive it.
 */
@Schema(description = "앱 가입 화면: 칸마다의 규칙, 물을 약관과 마케팅 받을 방법")
public record AppSignupFormView(
        @Schema(description = "칸 밑에 적을 규칙(웹 가입 화면과 같은 글)") Hints hints,
        @Schema(description = "약관(필수 먼저, 그다음 관리자가 켠 선택 동의). 필수 terms → agreeTerms, collection → agreeCollection, "
                + "선택은 optionalConsents에 id") List<Consent> consents,
        @Schema(description = "마케팅 정보를 받을 방법(관리자가 쓰는 것만). 마케팅(marketing)에 동의하면 channels에 하나 이상")
        List<MarketingChannelView> channels,
        @Schema(description = "개인정보처리방침 웹 주소(사이트 기준 경로)", example = "/legal/privacy") String privacyUrl) {

    @Schema(description = "가입 칸의 규칙")
    public record Hints(
            @Schema(example = "영문 소문자·숫자·점·밑줄·하이픈, 4~50자") String username,
            @Schema(example = "8~72자, 영문·숫자·특수문자 포함") String password,
            @Schema(description = "최대 글자 수는 사이트 설정", example = "2~30자") String nickname) {
    }

    @Schema(description = "가입 때 묻는 약관 하나")
    public record Consent(
            @Schema(example = "terms") String id,
            @Schema(example = "이용약관") String title,
            @Schema(description = "필수(동의해야 가입)") boolean required,
            @Schema(description = "약관 웹 주소(사이트 기준 경로)", example = "/legal/terms") String url) {
    }
}
