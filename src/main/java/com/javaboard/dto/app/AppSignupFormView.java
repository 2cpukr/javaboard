package com.javaboard.dto.app;

import com.javaboard.dto.member.MarketingChannelView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * What the app's sign-up screens ask, as the web's sign-up forms do: what may be typed in each box (in words, and as
 * rules to check before sending), the agreements (required ones, then the optional ones administrators switched on) and,
 * with the marketing consent, the ways to receive it.
 */
@Schema(description = "앱 가입 화면: 칸마다의 규칙, 물을 약관과 마케팅 받을 방법")
public record AppSignupFormView(
        @Schema(description = "칸 밑에 적을 규칙(웹 가입 화면과 같은 글)") Hints hints,
        @Schema(description = "보내기 전에 앱이 칸마다 볼 규칙(웹 가입 화면과 같은 것). 어긴 첫 규칙의 message를 보이고, missing이 있으면 "
                + "어긴 규칙들의 missing을 쉼표로 이어 뒤에 붙입니다. 서버는 받은 뒤 다시 봅니다") Rules rules,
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

    @Schema(description = "칸마다의 규칙, 말할 순서대로")
    public record Rules(List<Rule> username, List<Rule> password, List<Rule> nickname, List<Rule> email) {
    }

    @Schema(description = "칸에 쓴 글이 맞아야 하는 정규식(JavaScript·Dart에서도 같은 뜻)과 맞지 않을 때의 말")
    public record Rule(
            @Schema(example = "[0-9]") String pattern,
            @Schema(example = "비밀번호에 더 필요한 것: ") String message,
            @Schema(description = "함께 말할 모자란 것, 없으면 null", example = "숫자") String missing) {
    }

    @Schema(description = "가입 때 묻는 약관 하나")
    public record Consent(
            @Schema(example = "terms") String id,
            @Schema(example = "이용약관") String title,
            @Schema(description = "필수(동의해야 가입)") boolean required,
            @Schema(description = "약관 웹 주소(사이트 기준 경로)", example = "/legal/terms") String url) {
    }
}
