package com.javaboard.controller.app.notification;

import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.dto.app.AppPushView;
import com.javaboard.dto.notification.NotificationGroupChoice;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.app.push.AppPushService;
import com.javaboard.service.notification.NotificationGroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** App push: this device's token, the member's on/off choice, and which kinds of notifications they are told about. */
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
    private final NotificationGroupService groups;

    public AppPushController(AppPushService push, NotificationGroupService groups) {
        this.push = push;
        this.groups = groups;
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
    @Operation(summary = "푸시 켜기·끄기", description = "회원의 모든 기기에 적용(웹 알림 설정의 \"앱 푸시로\"와 같음). "
            + "알림 자체는 알림 목록에 그대로 쌓입니다.")
    public void enable(@RequestBody EnabledRequest enabled, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        push.enable(principal.getUserId(), required(enabled));
    }

    @GetMapping("/groups")
    @Operation(summary = "알려 줄 알림 종류", description = "회원이 받을 수 있는 종류와 켬·끔. 웹의 로그인 창에도 같이 적용. "
            + "포인트와 사이트 모음은 알림 목록에만 남아 여기에 없습니다.")
    public List<NotificationGroupChoice> groups(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return groups.choices(principal.getUserId());
    }

    @PutMapping(value = "/groups/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "알림 종류 하나 켜기·끄기", description = "회원의 모든 기기와 웹에 적용. 끌 수 없는 종류(choosable=false)는 400.")
    public void chooseGroup(@PathVariable NotificationGroup id, @RequestBody EnabledRequest enabled,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (!id.choosable()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "끄거나 켤 수 없는 알림입니다.");
        }
        groups.set(principal.getUserId(), id, required(enabled));
    }

    private static boolean required(EnabledRequest request) {
        if (request.enabled() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "enabled를 보내세요.");
        }
        return request.enabled();
    }

    private static Long session(HttpServletRequest request) {
        return AppTokenAuthentication.requireSessionId(request);
    }
}
