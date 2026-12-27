package com.javaboard.controller.app.member;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadCounts;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The numbers on the app's 알림 and 쪽지 tabs, asked for at every tab and each return to the app: both in one answer. */
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My activity", description = "회원 앱: 안 읽은 수")
public class AppUnreadController {

    private final UnreadCounters counters;

    public AppUnreadController(UnreadCounters counters) {
        this.counters = counters;
    }

    @GetMapping("/unread")
    @Operation(summary = "안 읽은 알림·쪽지 수", description = "한 번에 둘 다. 알림이나 쪽지 하나만 주는 "
            + "/api/v1/notifications/unread-count·/api/v1/messages/unread-count는 예전 앱을 위해 남겨 둠")
    public UnreadCounts unread(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return counters.current(principal.getUserId());
    }
}
