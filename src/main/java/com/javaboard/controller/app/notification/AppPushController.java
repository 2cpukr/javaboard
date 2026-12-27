package com.javaboard.controller.app.notification;

import com.javaboard.dto.app.AppPushView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.app.push.AppPushService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** App push: this device's token and the member's on/off choice (the only push setting members have). */
@RestController
@RequestMapping(value = "/api/v1/me/push", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Push", description = "회원 앱: 푸시 알림 기기 등록과 켜기·끄기")
public class AppPushController {

    /** The device's FCM token. */
    public record TokenRequest(String token) {
    }

    /** On or off for all the member's devices. */
    public record EnabledRequest(Boolean enabled) {
    }

    private final AppPushService push;

    public AppPushController(AppPushService push) {
        this.push = push;
    }

    @GetMapping
    @Operation(summary = "푸시 상태", description = "enabled(회원이 켬), registered(이 기기 토큰 있음), available(서버에 FCM 설정됨)")
    public AppPushView status(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request) {
        return push.status(principal.getUserId(), session(request));
    }

    @PutMapping(value = "/token", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "이 기기의 푸시 토큰 등록", description = "Firebase에서 받은 토큰. 토큰이 바뀌면 다시 보냅니다. 로그아웃하면 지워집니다.")
    public void register(@RequestBody TokenRequest token, HttpServletRequest request) {
        push.register(session(request), token.token());
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "푸시 켜기·끄기", description = "회원의 모든 기기에 적용(웹 알림 설정의 \"앱 푸시 알림 받기\"와 같음). "
            + "알림 자체는 알림 목록에 그대로 쌓입니다.")
    public void enable(@RequestBody EnabledRequest enabled, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (enabled.enabled() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "enabled를 보내세요.");
        }
        push.enable(principal.getUserId(), enabled.enabled());
    }

    private static Long session(HttpServletRequest request) {
        return AppTokenAuthentication.requireSessionId(request);
    }
}
