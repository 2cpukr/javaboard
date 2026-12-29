package com.javaboard.controller.app.member;

import com.javaboard.service.policy.PolicyDocuments;
import com.javaboard.dto.app.AppSignupFormView;
import com.javaboard.service.member.AccountBoxRules;
import com.javaboard.service.member.MemberConsentService;
import com.javaboard.service.policy.PolicyDocumentService;
import com.javaboard.service.restriction.SiteRestrictions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * What the app's sign-up screens ask (the web's {@code fragments/form :: policyConsent} and {@code boxRules}): read only
 * when one opens, so the app's start ({@code GET /api/v1/app}) stays light.
 */
@RestController
@Tag(name = "App - Account", description = "회원 앱: 회원가입, 아이디·비밀번호 찾기, 탈퇴")
public class AppSignupFormController {

    public static final String PATH = "/api/v1/auth/register";

    private final PolicyDocumentService policies;
    private final MemberConsentService consents;
    private final AccountBoxRules boxes;
    private final SiteRestrictions restrictions;

    public AppSignupFormController(PolicyDocumentService policies, MemberConsentService consents, AccountBoxRules boxes,
                                   SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.policies = policies;
        this.consents = consents;
        this.boxes = boxes;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "가입 화면", description = "웹 가입 화면과 같은 칸의 규칙(hints는 글, rules는 보내기 전에 볼 정규식), "
            + "약관(필수, 그다음 관리자가 켠 선택 동의)과 마케팅 정보를 받을 방법(관리자가 쓰는 것만). 아이디 가입과 SNS 가입 화면이 "
            + "함께 씁니다. 틀린 칸이 있으면 가입 요청이 400과 함께 칸마다 이유(errors)를 줍니다. "
            + "관리자가 회원가입을 막아 둔 동안은 안내 글과 함께 403(SIGNUP_CLOSED).")
    public AppSignupFormView form() {
        restrictions.requireSignupOpen();
        var asked = policies.signupConsents().stream()
                .map(policy -> new AppSignupFormView.Consent(policy.id(), policy.title(), policy.required(),
                        PolicyDocuments.page(policy.id())))
                .toList();
        return new AppSignupFormView(
                new AppSignupFormView.Hints(boxes.hint("username"), boxes.hint("password"), boxes.hint("nickname")),
                new AppSignupFormView.Rules(rules("username"), rules("password"), rules("nickname"), rules("email")),
                asked, consents.signupChannels(List.of()), PolicyDocuments.page(PolicyDocuments.PRIVACY));
    }

    private List<AppSignupFormView.Rule> rules(String box) {
        return boxes.of(box).stream()
                .map(rule -> new AppSignupFormView.Rule(rule.pattern(), rule.message(), rule.missing())).toList();
    }
}
