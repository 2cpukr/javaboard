package com.javaboard.controller.admin.report;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.controller.admin.member.AuthorActivityPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.report.BoardReportQueryService;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The author of a reported post or comment: their posts or comments on the whole site, from the report list (the
 * author's name), so an administrator who handles only reports sees them without the member menu.
 */
@AdminMenu(BoardReportQueryService.MENU)
@AdminPage
public class ReportAuthorActivityPageController {

    private final AuthorActivityPage page;

    public ReportAuthorActivityPageController(AuthorActivityPage page) {
        this.page = page;
    }

    /** {@code type} is {@code articles} (default) or {@code comments}, {@code board} one board, {@code page} 1-based. */
    @GetMapping(value = "/admin/reports/authors/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public String activity(@PathVariable Long id, @RequestParam(required = false) String type,
                           @RequestParam(required = false) Long board, @RequestParam(defaultValue = "1") int page,
                           Authentication authentication, Model model) {
        return this.page.show(model, authentication, id, type, board, page, "/admin/reports/authors/" + id,
                BoardReportQueryService.MENU, "/admin/reports", "신고 관리");
    }
}
