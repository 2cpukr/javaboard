package com.javaboard.controller.notification;

import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.notification.NotificationChannel;
import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.dto.notification.NotificationFilter;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.notification.NotificationChannelService;
import com.javaboard.service.notification.NotificationGroupService;
import com.javaboard.service.notification.NotificationQueryService;
import com.javaboard.service.notification.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The member's notifications page ({@code /notifications}, for every signed-in account, administrators included): the list newest first
 * (all, or only the unread ones with {@code ?filter=unread}),
 * opening one (marks it read and goes to it), reading the ones a post's page showed, marking all read, deleting one or
 * all, and how they are told about new ones ({@link NotificationChannel}) and about
 * which ({@link NotificationGroup}).
 */
@SitePage
@RequestMapping("/notifications")
public class NotificationController {

    private static final String PAGE = "/notifications";

    /** Before what each kind is, behind the question mark on a phone. */
    private static final String GROUPS_NOTE = "알림은 항상 이 페이지에 쌓이고, 고른 종류만 %s 알려 줍니다.\n\n";

    private final NotificationQueryService queries;
    private final NotificationService notifications;
    private final NotificationChannelService channels;
    private final NotificationGroupService groups;

    public NotificationController(NotificationQueryService queries, NotificationService notifications,
                                  NotificationChannelService channels, NotificationGroupService groups) {
        this.queries = queries;
        this.notifications = notifications;
        this.channels = channels;
        this.groups = groups;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "1") int page, @RequestParam(required = false) String filter,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        var shown = NotificationFilter.of(filter);
        // Opening the list sets the kept unread count again from the real one.
        model.addAttribute("unreadNotifications", queries.recountUnread(principal.getUserId()));
        model.addAttribute("list", queries.page(principal.getUserId(), page, shown));
        model.addAttribute("filter", shown);
        var ways = channels.choices(principal.getUserId());
        model.addAttribute("channels", ways);
        var choices = groups.choices(principal.getUserId());
        model.addAttribute("groups", choices);
        model.addAttribute("groupsNote", GROUPS_NOTE.formatted(ways.containsKey(NotificationChannel.APP_PUSH)
                ? "로그인 창과 앱 푸시로" : "로그인 창으로") + choices.stream()
                .map(choice -> choice.label() + ": " + choice.description()).collect(Collectors.joining("\n")));
        return "notifications/list";
    }

    /** Marks it read and goes where it leads; a missing one (or someone else's) goes back to the list. */
    @GetMapping("/{id}/open")
    public String open(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        try {
            var link = notifications.open(principal.getUserId(), id);
            return "redirect:" + (principal.getAdminUserId() != null && membersOnly(link) ? PAGE + "?membersOnly" : link);
        } catch (BusinessException e) {
            return "redirect:" + PAGE + "?missing";
        }
    }

    /** A page of {@code /my}, closed to an administrator's sign-in, except one's points. */
    private static boolean membersOnly(String link) {
        return link.matches("/my([/?#].*)?") && !link.startsWith("/my/points");
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                         @RequestParam(required = false) String filter,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        try {
            notifications.delete(principal.getUserId(), id);
        } catch (BusinessException e) {
            return "redirect:" + PAGE + "?missing";
        }
        var back = NotificationFilter.of(filter).link(page);
        return "redirect:" + PAGE + (back.isEmpty() ? "?deleted" : back + "&deleted");
    }

    /** The page of a post is shown to the member with what these are about ({@link ShownNotifications}). */
    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@RequestParam List<Long> ids, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        notifications.markRead(principal.getUserId(), ids);
    }

    @PostMapping("/read-all")
    public String readAll(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        notifications.markAllRead(principal.getUserId());
        return "redirect:" + PAGE + "?allRead";
    }

    @PostMapping("/delete-all")
    public String deleteAll(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        notifications.deleteAll(principal.getUserId());
        return "redirect:" + PAGE + "?cleared";
    }

    /**
     * {@code channels}: the channels to keep on; the others are switched off. {@code groups}: the kinds ticked, of those
     * {@code groupsShown}; only what differs from {@code groupsBefore}, the ones it was opened with, is saved.
     */
    @PostMapping("/settings")
    public String settings(@RequestParam(required = false) List<NotificationChannel> channels,
                           @RequestParam(defaultValue = "") Set<NotificationGroup> groups,
                           @RequestParam(defaultValue = "") Set<NotificationGroup> groupsBefore,
                           @RequestParam(defaultValue = "") Set<NotificationGroup> groupsShown,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        this.channels.choose(principal.getUserId(), channels == null || channels.isEmpty()
                ? EnumSet.noneOf(NotificationChannel.class) : EnumSet.copyOf(channels));
        this.groups.change(principal.getUserId(), groupsShown, groupsBefore, groups);
        return "redirect:" + PAGE + "?saved";
    }
}
