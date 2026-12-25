package com.javaboard.controller.app;

import com.javaboard.service.policy.PolicyDocuments;
import com.javaboard.dto.app.AppSignupFormView;
import com.javaboard.service.member.AccountBoxRules;
import com.javaboard.service.member.MemberConsentService;
import com.javaboard.service.policy.PolicyDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * What the app's sign-up screen asks (the web's {@code fragments/form :: policyConsent}): read only when that screen
 * opens, so the app's start ({@code GET /api/v1/app}) stays light.
 */
@RestController
@Tag(name = "App - Account", description = "회원 앱: 회원가입, 아이디·비밀번호 찾기, 탈퇴")
public class AppSignupFormController {

    public static final String PATH = "/api/v1/auth/register";

    private final PolicyDocumentService policies;
    private final MemberConsentService consents;
    private final AccountBoxRules boxes;

    public AppSignupFormController(PolicyDocumentService policies, MemberConsentService consents, AccountBoxRules boxes) {
        this.policies = policies;
        this.consents = consents;
        this.boxes = boxes;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "가입 화면", description = "웹 가입 화면과 같은 칸의 규칙(hints), 약관(필수, 그다음 관리자가 켠 선택 동의)과 "
            + "마케팅 정보를 받을 방법(관리자가 쓰는 것만). 앱은 이대로 규칙과 체크 칸을 보여 주고 POST로 가입합니다. "
            + "틀린 칸이 있으면 POST가 400과 함께 칸마다 이유(errors)를 줍니다.")
    public AppSignupFormView form() {
        var asked = policies.signupConsents().stream()
                .map(policy -> new AppSignupFormView.Consent(policy.id(), policy.title(), policy.required(),
                        PolicyDocuments.page(policy.id())))
                .toList();
        return new AppSignupFormView(
                new AppSignupFormView.Hints(boxes.hint("username"), boxes.hint("password"), boxes.hint("nickname")),
                asked, consents.signupChannels(List.of()), PolicyDocuments.page(PolicyDocuments.PRIVACY));
    }
}
