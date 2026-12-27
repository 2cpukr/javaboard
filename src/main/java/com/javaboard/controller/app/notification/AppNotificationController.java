package com.javaboard.controller.app.notification;

import com.javaboard.dto.app.AppDestination;
import com.javaboard.dto.notification.NotificationFilter;
import com.javaboard.dto.notification.NotificationListView;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.notification.NotificationQueryService;
import com.javaboard.service.notification.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

import java.util.Map;

/**
 * The member's notifications in the app: the same list as the web's notifications page (same kinds and settings),
 * opening one (read, and where it leads as an app screen), and clearing them.
 */
@RestController
@RequestMapping(value = "/api/v1/notifications", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Notifications", description = "회원 앱: 알림 목록, 읽기, 지우기")
public class AppNotificationController {

    private final NotificationQueryService queries;
    private final NotificationService notifications;

    public AppNotificationController(NotificationQueryService queries, NotificationService notifications) {
        this.queries = queries;
        this.notifications = notifications;
    }

    @GetMapping
    @Operation(summary = "알림 목록", description = "새것부터 한 쪽에 20개, 전체·안 읽은 수. filter=unread면 안 읽은 것만"
            + "(total은 그래도 전체 수, 응답 filter는 all 또는 unread)")
    public NotificationListView list(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(required = false) String filter,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        queries.recountUnread(principal.getUserId());
        return queries.page(principal.getUserId(), page, NotificationFilter.of(filter));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "안 읽은 알림 수")
    public Map<String, Long> unread(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return Map.of("unread", queries.unreadCount(principal.getUserId()));
    }

    @PostMapping("/{id}/open")
    @Operation(summary = "알림 열기", description = "읽음으로 바꾸고 갈 곳을 줍니다: ARTICLE(게시판 코드·글·댓글 번호), POINTS, "
            + "MESSAGE(쪽지 번호), WEB(웹 주소). 앱은 이 값으로 앱 안 화면을 엽니다.")
    public AppDestination open(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return AppDestination.of(notifications.open(principal.getUserId(), id));
    }

    @PostMapping("/read-all")
    @Operation(summary = "모두 읽음")
    public Map<String, Integer> readAll(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return Map.of("count", notifications.markAllRead(principal.getUserId()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "알림 지우기")
    public void delete(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        notifications.delete(principal.getUserId(), id);
    }

    @DeleteMapping
    @Operation(summary = "알림 모두 지우기")
    public Map<String, Integer> deleteAll(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return Map.of("count", notifications.deleteAll(principal.getUserId()));
    }
}
