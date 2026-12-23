package com.javaboard.controller.admin.errorlog;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.errorlog.ErrorLogQueryService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The error records screen: unexpected server errors (500) with their stack traces, or per month the client addresses
 * that asked for addresses without a page (404), most first, to block crawlers. Refused requests (401, 403) are in the
 * security log.
 */
@AdminMenu(value = ErrorLogQueryService.MENU, label = "오류 기록", group = "차단", order = 25,
        icon = "M12 9v3.75m9-.75a9 9 0 1 1-18 0 9 9 0 0 1 18 0Zm-9 3.75h.008v.008H12v-.008Z")
@AdminPage
public class ErrorLogPageAdminController {

    static final String NOT_FOUND = "not-found";

    private final ErrorLogQueryService errorLogs;

    public ErrorLogPageAdminController(ErrorLogQueryService errorLogs) {
        this.errorLogs = errorLogs;
    }

    /** {@code view} is {@value #NOT_FOUND} for the addresses without a page, anything else for server errors. */
    @GetMapping(value = "/admin/error-logs", produces = MediaType.TEXT_HTML_VALUE)
    public String errorLogsPage(@RequestParam(required = false) String view, @RequestParam(required = false) String month,
                                @RequestParam(defaultValue = "1") int page, Model model) {
        boolean notFound = NOT_FOUND.equals(view);
        model.addAttribute("notFoundView", notFound);
        if (notFound) {
            var shown = errorLogs.month(month);
            model.addAttribute("month", shown);
            AdminListPage.show(model, "addresses", page, number -> errorLogs.notFound(shown, number));
            model.addAttribute("listUrl", "/admin/error-logs?view=" + NOT_FOUND + "&month=" + shown.month());
        } else {
            AdminListPage.show(model, "errors", page, errorLogs::serverErrors);
            model.addAttribute("listUrl", "/admin/error-logs");
        }
        return "admin/error-logs";
    }
}
