package com.javaboard.controller.message;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.message.MessageBox;
import com.javaboard.dto.message.MessageSearch;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.MessageQueryService;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.message.MessageKeeping;
import com.javaboard.service.message.MessageRetention;
import com.javaboard.exception.BusinessException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * The member's message boxes ({@code templates/messages/}, opened in a popup window by {@code site-ui/popup.js}):
 * received, sent and kept messages, one message, removing and keeping them. Only signed-in members reach it.
 */
@SitePage
@RequestMapping("/messages")
public class MessagePageController {

    private final MessageQueryService queries;
    private final MessageService messages;
    private final com.javaboard.service.report.MessageReportService reports;
    private final MessageKeeping keeping;
    private final MessageRetention retention;

    public MessagePageController(MessageQueryService queries, MessageService messages,
                                 com.javaboard.service.report.MessageReportService reports, MessageKeeping keeping,
                                 MessageRetention retention) {
        this.keeping = keeping;
        this.retention = retention;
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
                        @RequestParam(defaultValue = "1") int page,
                        @RequestParam(required = false) MessageSearch.Field field, @RequestParam(required = false) String q,
                        Model model) {
        return list(principal, MessageBox.INBOX, page, new MessageSearch(field, q), model);
    }

    @GetMapping("/sent")
    public String sent(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) MessageSearch.Field field, @RequestParam(required = false) String q,
                       Model model) {
        return list(principal, MessageBox.SENT, page, new MessageSearch(field, q), model);
    }

    @GetMapping("/kept")
    public String kept(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) MessageSearch.Field field, @RequestParam(required = false) String q,
                       Model model) {
        return list(principal, MessageBox.KEPT, page, new MessageSearch(field, q), model);
    }

    /**
     * Keeps the checked messages of a box (or one from its own page, {@code back} its address) past the retention
     * period, or stops keeping them ({@code keep=false}).
     */
    @PostMapping("/keep")
    public String keep(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(name = "ids", required = false) List<Long> ids,
                       @RequestParam(defaultValue = "true") boolean keep,
                       @RequestParam(defaultValue = "inbox") String box,
                       @RequestParam(required = false) Long back, RedirectAttributes redirect) {
        try {
            int done = keeping.keep(principal.getUserId(), ids == null ? List.of() : ids, keep);
            redirect.addAttribute(keep ? "kept" : "unkept", done);
        } catch (BusinessException refused) {
            redirect.addFlashAttribute("keepError", refused.getMessage());
        }
        return back != null ? "redirect:/messages/" + back : "redirect:/messages/" + MessageBox.ofPath(box).path();
    }

    /**
     * One message. {@code page}, {@code field} and {@code q} are the list it was opened from, so "목록" goes back to
     * that page and search (user request 2026-12-20).
     */
    @GetMapping("/{id}")
    public String view(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable Long id,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) MessageSearch.Field field, @RequestParam(required = false) String q,
                       Model model) {
        model.addAttribute("message", queries.open(principal.getUserId(), id));
        model.addAttribute("listQuery", new MessageSearch(field, q).link(page));
        model.addAttribute("messageReports", reports.enabled());
        // Read again: MessageBadgeAdvice read the count before opening marked this one read.
        model.addAttribute("unreadMessages", queries.unreadCount(principal.getUserId()));
        return "messages/view";
    }

    /** Removes the checked messages of a box, or one message from its own page. */
    @PostMapping("/delete")
    public String delete(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                         @RequestParam(name = "ids", required = false) List<Long> ids,
                         @RequestParam(defaultValue = "inbox") String box) {
        int removed = messages.remove(principal.getUserId(), ids == null ? List.of() : ids);
        return "redirect:/messages/" + MessageBox.ofPath(box).path() + "?deleted=" + removed;
    }

    private String list(DatabaseUserPrincipal principal, MessageBox box, int page, MessageSearch search, Model model) {
        // Opening a box sets the kept unread count again from the real one.
        model.addAttribute("unreadMessages", queries.recountUnread(principal.getUserId()));
        model.addAttribute("box", queries.page(principal.getUserId(), box, page, search));
        model.addAttribute("retentionPeriod", retention.period());
        model.addAttribute("keepLimit", keeping.limit());
        return "messages/list";
    }
}
