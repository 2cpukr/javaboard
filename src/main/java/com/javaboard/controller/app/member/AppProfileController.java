package com.javaboard.controller.app.member;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppProfileSaved;
import com.javaboard.dto.app.AppProfileView;
import com.javaboard.dto.app.AppUsernameRequest;
import com.javaboard.dto.member.OptionalConsentForm;
import com.javaboard.dto.member.ProfileForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.app.AppReauthTickets;
import com.javaboard.service.app.AppSessionService;
import com.javaboard.service.app.UsernameChange;
import com.javaboard.service.member.MemberConsentService;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.SocialAccountQueryService;
import com.javaboard.service.member.verification.EmailVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The member's own page in the app, as the web's 내 정보 (/my/profile): profile (nickname, email, password), the
 * username generated at SNS sign-up (once), optional agreements and the email verification mail. The same forms and
 * rules as the web; a password change keeps this device signed in with new tokens and ends the other sign-ins.
 */
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My page", description = "회원 앱: 내 정보 수정, 동의, 인증 메일")
public class AppProfileController {

    private final MemberSelfService members;
    private final SocialAccountQueryService socialAccounts;
    private final MemberConsentService consents;
    private final EmailVerificationService verification;
    private final AppSessionService sessions;
    private final CheckedForms forms;
    private final AppReauthTickets reauth;
    private final UsernameChange usernameChange;
    private final MemberEmailCheck emailCheck;

    public AppProfileController(MemberSelfService members, SocialAccountQueryService socialAccounts,
                                MemberConsentService consents, EmailVerificationService verification,
                                AppSessionService sessions, CheckedForms forms, AppReauthTickets reauth,
                                UsernameChange usernameChange, MemberEmailCheck emailCheck) {
        this.emailCheck = emailCheck;
        this.usernameChange = usernameChange;
        this.reauth = reauth;
        this.members = members;
        this.socialAccounts = socialAccounts;
        this.consents = consents;
        this.verification = verification;
        this.sessions = sessions;
        this.forms = forms;
    }

    @GetMapping("/profile")
    @Operation(summary = "내 정보 화면")
    public AppProfileView profile(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return view(principal.getUserId());
    }

    @PutMapping(value = "/profile", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "내 정보 수정", description = "nickname, email, 바꿀 때만 newPassword·newPasswordConfirm. 확인용 currentPassword. "
            + "비밀번호가 없는 SNS 가입 계정은 닉네임만 바꿀 때는 확인 없음, 이메일을 바꾸거나 처음 비밀번호를 정할 때는 "
            + "본인 재확인 티켓(reauthTicket, /api/v1/me/reauth, 10분·한 번)이 필요(없으면 400). 비밀번호를 바꾸면 tokens에 이 기기의 새 토큰")
    public AppProfileSaved update(@RequestBody ProfileForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                  HttpServletRequest request) {
        Long userId = principal.getUserId();
        forms.checked(form);
        emailCheck.requireTakesMail(userId, form.getEmail());
        members.updateProfile(userId, form, id -> reauth.take(id, form.getReauthTicket()));
        var tokens = form.getNewPassword() == null ? null : sessions.keepAfterPasswordChange(AppTokenAuthentication.requireSessionId(request),
                request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
        return new AppProfileSaved(view(userId), tokens);
    }

    @PutMapping(value = "/username", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "아이디 바꾸기", description = "SNS 가입 때 만들어진 아이디만, 한 번. username과 함께 비밀번호(password)나 "
            + "본인 재확인 티켓(reauthTicket, /api/v1/me/reauth, 10분·한 번)이 필요(없으면 400)")
    public AppProfileView username(@RequestBody AppUsernameRequest request, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        usernameChange.inApp(principal.getUserId(), forms.checked(request.toForm()).getUsername(), request.password(),
                id -> reauth.take(id, request.reauthTicket()), "/api/v1/me/username");
        return view(principal.getUserId());
    }

    @PutMapping(value = "/consents", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "선택 동의 바꾸기", description = "{\"agreed\": [동의할 문서 키], \"channels\": [마케팅 수신 방법 "
            + "email·sms·notification·message]}; 빠진 선택 동의는 철회. channels를 빼면 수신 방법은 그대로(마케팅에 새로 "
            + "동의하면 모두), 마케팅에 동의하면서 보내면 하나 이상. 화면을 열 때의 값(agreedBefore·channelsBefore)을 함께 "
            + "보내면 회원이 바꾼 것만 저장해, 그사이 다른 곳에서 철회한 동의가 되살아나지 않음")
    public AppProfileView consents(@RequestBody OptionalConsentForm form,
                                   @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        consents.updateOptional(principal.getUserId(), forms.checked(form));
        return view(principal.getUserId());
    }

    @PostMapping("/email-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "인증 메일 다시 보내기", description = "기다리는 인증이 없으면 400, 너무 자주·하루 한도면 429")
    public void resendVerification(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        verification.resend(principal.getUserId());
    }

    private AppProfileView view(Long userId) {
        return new AppProfileView(members.profile(userId), verification.pending(userId), consents.optional(userId),
                socialAccounts.links(userId));
    }
}
