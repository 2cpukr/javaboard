package com.javaboard.controller.app.member;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppSignInView;
import com.javaboard.dto.app.AppSocialLinkRequest;
import com.javaboard.dto.app.AppSocialRegisterRequest;
import com.javaboard.dto.app.AppSocialSignupRequest;
import com.javaboard.dto.app.AppSocialSignupView;
import com.javaboard.dto.member.SocialLinkCandidate;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.app.AppSignIn;
import com.javaboard.security.app.AppSocialSignups;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.turnstile.AppHumanCheck;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.member.SocialLinkConfirmService;
import com.javaboard.service.restriction.SiteRestrictions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The app's own screens after an SNS sign-in that has no member yet: what the web asks on its sign-up and link pages
 * ({@code SocialSignupController}), with the ticket the app's browser came back with ({@link AppSocialSignups}). Either
 * way the member is signed in at once.
 */
@RestController
@Tag(name = "App - Account", description = "회원 앱: 회원가입, 아이디·비밀번호 찾기, 탈퇴")
public class AppSocialSignupController {

    public static final String WAITING = "/api/v1/auth/social/signup";
    public static final String REGISTER = "/api/v1/auth/social/register";
    public static final String LINK = SocialLinkConfirmService.APP_PATH;

    private final AppSocialSignups signups;
    private final MemberSocialService members;
    private final SocialLinkConfirmService links;
    private final SocialProviders providers;
    private final MemberEmailCheck emailCheck;
    private final CheckedForms forms;
    private final AppSignIn signIn;
    private final AppHumanCheck humanCheck;
    private final SiteRestrictions restrictions;

    public AppSocialSignupController(AppSocialSignups signups, MemberSocialService members, SocialLinkConfirmService links,
                                     SocialProviders providers, MemberEmailCheck emailCheck, CheckedForms forms, AppSignIn signIn,
                                     AppHumanCheck humanCheck, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.humanCheck = humanCheck;
        this.signups = signups;
        this.members = members;
        this.links = links;
        this.providers = providers;
        this.emailCheck = emailCheck;
        this.forms = forms;
        this.signIn = signIn;
    }

    @PostMapping(value = WAITING, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "SNS 가입 화면", description = "처음 온 SNS 계정이면 브라우저가 signInCallback?signup=...으로 돌아옵니다. "
            + "그 값(ticket)과 verifier로 채울 닉네임·이메일을 받고, 같은 이메일로 가입한 계정이 있으면 account도 받습니다. "
            + "물을 약관과 칸의 규칙은 GET /api/v1/auth/register와 같습니다. 기다리는 시간이 지났으면 401(SNS 로그인부터 다시).")
    public AppSocialSignupView waiting(@Valid @RequestBody AppSocialSignupRequest request) {
        var profile = signups.account(request.ticket(), request.verifier());
        var account = links.candidate(profile)
                .map(found -> new AppSocialSignupView.Account(found.maskedUsername(), refusal(found)));
        if (account.isEmpty()) {
            restrictions.requireSignupOpen();
        }
        var form = members.suggestedForm(profile);
        return new AppSocialSignupView(providers.label(profile.provider()), form.getNickname(), form.getEmail(), account.orElse(null));
    }

    private static String refusal(SocialLinkCandidate account) {
        if (account.linkable()) {
            return null;
        }
        return account.admin() ? SocialLinkConfirmService.ADMIN_REFUSED : SocialLinkConfirmService.NO_PASSWORD;
    }

    @PostMapping(value = REGISTER, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "SNS 회원가입", description = "웹 SNS 가입과 같은 칸과 규칙(닉네임, 이메일, 필수 약관 agreeTerms·agreeCollection, "
            + "선택 동의 optionalConsents)에 만 14세 이상 확인(over14)을 더합니다. 아이디는 자동으로 만들고, 가입하면 바로 로그인된 토큰을 줍니다. "
            + "틀린 칸이 있으면 400(errors), 같은 ticket으로 고쳐서 다시 보냅니다. 사람 확인이 필요하면 회원가입과 같은 403(HUMAN_CHECK_REQUIRED).")
    public AppSignInView register(@RequestBody AppSocialRegisterRequest form, HttpServletRequest request) {
        restrictions.requireSignupOpen();
        humanCheck.require(request);
        var profile = signups.account(form.getTicket(), form.getVerifier());
        forms.checked(form);
        emailCheck.requireTakesMail(profile, form.getEmail());
        var member = members.register(profile, form);
        signups.finish(form.getTicket());
        return signIn.social(member.getId(), profile, form.getDeviceName(), request);
    }

    @PostMapping(value = LINK, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "같은 이메일 계정에 SNS 연동", description = "그 계정의 비밀번호가 맞으면 SNS를 연동하고 로그인된 토큰을 줍니다. "
            + "틀리면 400, 로그인과 같은 시도 제한(차단 중 429).")
    public AppSignInView link(@Valid @RequestBody AppSocialLinkRequest link, HttpServletRequest request) {
        var profile = signups.account(link.ticket(), link.verifier());
        var userId = links.confirm(profile, link.password(), LINK, request.getRemoteAddr(), SecurityFailureAuditor.userAgent(request));
        signups.finish(link.ticket());
        return signIn.social(userId, profile, link.deviceName(), request);
    }
}
