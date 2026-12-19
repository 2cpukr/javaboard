package com.javaboard.controller.message;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.message.MessageBox;
import com.javaboard.dto.message.MessageSearch;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.MessageQueryService;
import com.javaboard.service.message.MessageService;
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
 * received and sent messages, one message, and removing them. Only signed-in members reach it.
 */
@SitePage
@RequestMapping("/messages")
public class MessagePageController {

    private final MessageQueryService queries;
    private final MessageService messages;
    private final com.javaboard.service.report.MessageReportService reports;

    public MessagePageController(MessageQueryService queries, MessageService messages,
                                 com.javaboard.service.report.MessageReportService reports) {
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

    @GetMapping("/{id}")
    public String view(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable Long id, Model model) {
        model.addAttribute("message", queries.open(principal.getUserId(), id));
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
        return "redirect:/messages/" + (MessageBox.SENT.path().equals(box) ? MessageBox.SENT.path() : MessageBox.INBOX.path())
                + "?deleted=" + removed;
    }

    private String list(DatabaseUserPrincipal principal, MessageBox box, int page, MessageSearch search, Model model) {
        // Opening a box sets the kept unread count again from the real one.
        model.addAttribute("unreadMessages", queries.recountUnread(principal.getUserId()));
        model.addAttribute("box", queries.page(principal.getUserId(), box, page, search));
        return "messages/list";
    }
}
