package com.javaboard.controller.app.member;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppRegisterRequest;
import com.javaboard.dto.app.AppSignInView;
import com.javaboard.dto.member.FindPasswordForm;
import com.javaboard.dto.member.FindUsernameForm;
import com.javaboard.dto.member.WithdrawForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SignupLimit;
import com.javaboard.security.app.AppSignIn;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.security.turnstile.AppHumanCheck;
import com.javaboard.service.app.AppReauthTickets;
import com.javaboard.service.app.AppSessionService;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.recovery.AccountRecoveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The member's own account in the app, with the web's rules: signing up (the sign-up limits, the same form and
 * agreements, plus the 14+ confirmation), finding the username or a password reset link by mail, and withdrawing.
 */
@RestController
@Tag(name = "App - Account", description = "회원 앱: 회원가입, 아이디·비밀번호 찾기, 탈퇴")
public class AppAccountController {

    private final MemberSelfService members;
    private final SignupLimit signupLimit;
    private final AccountRecoveryService recovery;
    private final AppSignIn signIn;
    private final AppSessionService sessions;
    private final CheckedForms forms;
    private final AppReauthTickets reauth;
    private final MemberEmailCheck emailCheck;
    private final AppHumanCheck humanCheck;

    public AppAccountController(MemberSelfService members, SignupLimit signupLimit, AccountRecoveryService recovery,
                                AppSignIn signIn, AppSessionService sessions, CheckedForms forms, AppReauthTickets reauth,
                                MemberEmailCheck emailCheck, AppHumanCheck humanCheck) {
        this.humanCheck = humanCheck;
        this.emailCheck = emailCheck;
        this.reauth = reauth;
        this.members = members;
        this.signupLimit = signupLimit;
        this.recovery = recovery;
        this.signIn = signIn;
        this.sessions = sessions;
        this.forms = forms;
    }

    @PostMapping(value = "/api/v1/auth/register", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "회원가입", description = "웹 가입과 같은 칸과 규칙(아이디, 비밀번호와 확인, 닉네임, 이메일, "
            + "필수 약관 agreeTerms·agreeCollection, 선택 동의 optionalConsents)에 만 14세 이상 확인(over14)을 더합니다. "
            + "웹과 같은 가입 횟수 제한이 있습니다. 가입하면 바로 로그인된 토큰을 줍니다. "
            + "관리자가 회원가입에 사람 확인을 켰으면 403(code HUMAN_CHECK_REQUIRED): 앱이 웹뷰로 /challenge/app을 열어 받은 티켓을 "
            + "X-Human-Ticket 헤더에 넣어 다시 보냅니다(10분, 같은 IP).")
    public AppSignInView register(@RequestBody AppRegisterRequest form, HttpServletRequest request) {
        humanCheck.require(request);
        // Every submission counts, invalid ones too, as on the sign-up page (SignupLimit).
        signupLimit.count(AuditRecorder.currentOrigin().ipAddress());
        forms.checked(form);
        emailCheck.requireTakesMail(form.getEmail());
        return signIn.signUp(members.register(form).getId(), form.getDeviceName(), request);
    }

    @PostMapping(value = "/api/v1/auth/find-username", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "아이디 찾기", description = "가입 이메일로 아이디를 보냅니다. 회원인지 알려 주지 않으려고 항상 202입니다. "
            + "메일이 설정되지 않았으면 404(앱 시작 정보의 accountRecovery가 false).")
    public void findUsername(@RequestBody FindUsernameForm form) {
        requireRecovery();
        recovery.sendUsername(forms.checked(form).getEmail());
    }

    @PostMapping(value = "/api/v1/auth/find-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "비밀번호 찾기", description = "아이디와 이메일이 한 회원의 것이면 비밀번호 재설정 링크(웹 화면)를 메일로 "
            + "보냅니다. 항상 202, 메일이 설정되지 않았으면 404.")
    public void findPassword(@RequestBody FindPasswordForm form) {
        requireRecovery();
        forms.checked(form);
        recovery.sendResetLink(form.getUsername(), form.getEmail());
    }

    @DeleteMapping(value = "/api/v1/me", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "탈퇴", description = "비밀번호(password)로 확인합니다. 비밀번호가 없는 계정(SNS 가입)은 본인 재확인 "
            + "티켓(reauthTicket, /api/v1/me/reauth, 10분·한 번)으로 확인합니다. 탈퇴하면 이 기기를 포함한 모든 로그인이 끝납니다.")
    public void withdraw(@RequestBody WithdrawForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         HttpServletRequest request) {
        members.withdraw(principal.getUserId(), form, id -> reauth.take(id, form.getReauthTicket()));
        AppTokenAuthentication.sessionId(request).ifPresent(sessions::signOut);
    }

    private void requireRecovery() {
        if (!recovery.available()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "아이디·비밀번호 찾기를 쓸 수 없습니다.");
        }
    }
}
