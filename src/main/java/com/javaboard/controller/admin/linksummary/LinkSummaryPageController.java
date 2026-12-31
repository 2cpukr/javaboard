package com.javaboard.controller.admin.linksummary;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.linksummary.LinkSummaryAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** AI 링크 요약: on or off, each AI's prompt, and trying a link before it is on. */
@AdminMenu(value = LinkSummaryAdminService.MENU, label = "AI 링크 요약", superAdminOnly = true, group = "AI", order = 55,
        icon = "M13.19 8.688a4.5 4.5 0 0 1 1.242 7.244l-4.5 4.5a4.5 4.5 0 0 1-6.364-6.364l1.757-1.757m13.35-.622 1.757-1.757a4.5 4.5 0 0 0-6.364-6.364l-4.5 4.5a4.5 4.5 0 0 0 1.242 7.244")
@AdminPage
public class LinkSummaryPageController {

    private final LinkSummaryAdminService service;

    public LinkSummaryPageController(LinkSummaryAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/link-summary", produces = MediaType.TEXT_HTML_VALUE)
    public String linkSummary(Model model) {
        model.addAttribute("links", service.view());
        return "admin/link-summary";
    }
}
