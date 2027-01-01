package com.javaboard.controller.app.member;

import com.javaboard.dto.app.AppSignInPage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.app.OtherSignIns;
import com.javaboard.service.app.SignInDevices;
import com.javaboard.service.member.signin.SignInHistory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Where the member is signed in, in the app as on the web (/my/sign-ins): the sign-in history, and the devices signed
 * in, to sign one or all the others out.
 */
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My activity", description = "회원 앱: 로그인 기록, 로그인한 기기")
public class AppSignInController {

    private final SignInHistory signIns;
    private final SignInDevices devices;
    private final OtherSignIns others;

    public AppSignInController(SignInHistory signIns, SignInDevices devices, OtherSignIns others) {
        this.signIns = signIns;
        this.devices = devices;
        this.others = others;
    }

    @GetMapping("/sign-ins")
    @Operation(summary = "내 로그인 기록", description = "최근 90일의 로그인 성공과 내 계정으로 실패한 시도, 새것부터 한 쪽 "
            + SignInHistory.PAGE_SIZE + "개(웹 /my/sign-ins와 같음)")
    public AppSignInPage signIns(@RequestParam(defaultValue = "1") int page,
                                 @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return AppSignInPage.of(signIns.page(principal.getUserId(), page));
    }

    @GetMapping("/devices")
    @Operation(summary = "로그인한 기기", description = "지금 로그인되어 있는 브라우저·앱·AI 앱. 이 앱이 맨 위(current), 나머지는 마지막에 쓴 순서. method는 로그인 방법(username 또는 SNS id, 모르면 null), methodName은 그 이름, signedIn은 로그인한 시각")
    public List<SignInDevices.Device> devices(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                              HttpServletRequest request) {
        return devices.list(principal.getUserId(), SignInDevices.app(AppTokenAuthentication.requireSessionId(request)));
    }

    @DeleteMapping("/devices/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "기기 하나 로그아웃", description = "key는 목록의 값. 이미 로그아웃되었거나 이 앱이면 404")
    public void endDevice(@PathVariable String key, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                          HttpServletRequest request) {
        if (!devices.end(principal.getUserId(), key,
                SignInDevices.app(AppTokenAuthentication.requireSessionId(request)))) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이미 로그아웃된 기기입니다.");
        }
    }

    @PostMapping("/sign-ins/end-others")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "다른 기기 모두 로그아웃", description = "이 앱의 로그인만 남기고 다른 컴퓨터·휴대폰·앱의 로그인과 연결한 AI 앱을 모두 끊음")
    public void endOtherSignIns(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request) {
        others.endFromApp(principal.getUserId(), AppTokenAuthentication.requireSessionId(request));
    }
}
