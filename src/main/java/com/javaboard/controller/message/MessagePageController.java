package com.javaboard.controller.message;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.message.MessageBox;
import com.javaboard.dto.message.MessagePlace;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.MessageQueryService;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.message.MessageKeeping;
import com.javaboard.service.message.MessagePhotos;
import com.javaboard.service.message.MessageBoxNotice;
import com.javaboard.service.notification.NotificationQueryService;
import com.javaboard.exception.BusinessException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * The member's message boxes ({@code templates/messages/}, opened in a popup window by {@code site-ui/common.js}):
 * received, sent and kept messages, one message, removing and keeping them. Only signed-in members reach it. Every
 * address takes the page and search a member is at ({@link MessagePlace}), and removing or keeping messages goes back to it.
 */
@SitePage
@RequestMapping("/messages")
public class MessagePageController {

    private final MessageQueryService queries;
    private final MessageService messages;
    private final com.javaboard.service.report.MessageReportService reports;
    private final MessageKeeping keeping;
    private final MessageBoxNotice notice;
    private final NotificationQueryService notifications;
    private final MessagePhotos photos;

    public MessagePageController(MessageQueryService queries, MessageService messages,
                                 com.javaboard.service.report.MessageReportService reports, MessageKeeping keeping,
                                 MessageBoxNotice notice, NotificationQueryService notifications, MessagePhotos photos) {
        this.photos = photos;
        this.notifications = notifications;
        this.keeping = keeping;
        this.notice = notice;
        this.reports = reports;
        this.queries = queries;
        this.messages = messages;
    }

    @GetMapping
    public String home() {
        return "redirect:/messages/inbox";
    }

    @GetMapping("/inbox")
    public String inbox(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                        @ModelAttribute("place") MessagePlace place, Model model) {
        return list(principal, MessageBox.INBOX, place, model);
    }

    @GetMapping("/sent")
    public String sent(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @ModelAttribute("place") MessagePlace place, Model model) {
        return list(principal, MessageBox.SENT, place, model);
    }

    @GetMapping("/kept")
    public String kept(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @ModelAttribute("place") MessagePlace place, Model model) {
        return list(principal, MessageBox.KEPT, place, model);
    }

    /**
     * Keeps the checked messages of a box (or one from its own page, {@code back} its id) past the retention period, or
     * stops keeping them ({@code keep=false}).
     */
    @PostMapping("/keep")
    public String keep(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(name = "ids", required = false) List<Long> ids,
                       @RequestParam(defaultValue = "true") boolean keep, @RequestParam(required = false) Long back,
                       @ModelAttribute("place") MessagePlace place, RedirectAttributes redirect) {
        try {
            int done = keeping.keep(principal.getUserId(), ids == null ? List.of() : ids, keep);
            redirect.addAttribute(keep ? "kept" : "unkept", done);
        } catch (BusinessException refused) {
            redirect.addFlashAttribute("keepError", refused.getMessage());
        }
        return back != null ? "redirect:/messages/" + back + place.messageQuery() : toList(place);
    }

    /** One message; "목록" goes back to the list it was opened from ({@code place}, user request 2026-12-20). */
    @GetMapping("/{id}")
    public String view(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable Long id,
                       @ModelAttribute("place") MessagePlace place, Model model) {
        var message = queries.open(principal.getUserId(), id);
        model.addAttribute("message", message);
        model.addAttribute("photos", photos.of(id, message.photoGroupId()));
        model.addAttribute("messageReports", reports.enabled());
        // Read again (once for both): opening marked this one and its notification read after the page's advices read them.
        model.addAttribute("unreadMessages", queries.unreadCount(principal.getUserId()));
        if (model.containsAttribute("unreadNotifications")) {
            model.addAttribute("unreadNotifications", notifications.unreadCount(principal.getUserId()));
        }
        return "messages/view";
    }

    /** Removes the checked messages of a box, or one message from its own page. */
    @PostMapping("/delete")
    public String delete(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                         @RequestParam(name = "ids", required = false) List<Long> ids,
                         @ModelAttribute("place") MessagePlace place, RedirectAttributes redirect) {
        int removed = messages.remove(principal.getUserId(), ids == null ? List.of() : ids);
        redirect.addAttribute("deleted", removed);
        return toList(place);
    }

    /** The box, page and search the messages were changed on; a page emptied by it shows the one before. */
    private static String toList(MessagePlace place) {
        return "redirect:/messages/" + MessageBox.ofPath(place.box()).path() + place.listQuery();
    }

    private String list(DatabaseUserPrincipal principal, MessageBox box, MessagePlace asked, Model model) {
        // Opening a box sets the kept unread count again from the real one.
        model.addAttribute("unreadMessages", queries.recountUnread(principal.getUserId()));
        var shown = queries.page(principal.getUserId(), box, asked.pageNumber(), asked.search());
        model.addAttribute("box", shown);
        model.addAttribute("place", MessagePlace.of(shown));
        model.addAttribute("boxNotice", notice.of(box));
        return "messages/list";
    }
}
