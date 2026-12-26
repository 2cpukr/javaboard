package com.javaboard.controller.admin.errorlog;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.errorlog.ErrorLogQueryService;
import com.javaboard.service.errorlog.RefusedKind;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/**
 * The error records screen: over a period of days, unexpected server errors (500) with their stack traces, or the client
 * addresses that asked for addresses without a page (404) or pages their account may not open (403), the admin area's
 * apart ({@link RefusedKind}), most first, to block crawlers. Who was refused is in the security log.
 */
@AdminMenu(value = ErrorLogQueryService.MENU, label = "오류 기록", group = "차단", order = 25,
        icon = "M12 9v3.75m9-.75a9 9 0 1 1-18 0 9 9 0 0 1 18 0Zm-9 3.75h.008v.008H12v-.008Z")
@AdminPage
public class ErrorLogPageAdminController {

    private final ErrorLogQueryService errorLogs;

    public ErrorLogPageAdminController(ErrorLogQueryService errorLogs) {
        this.errorLogs = errorLogs;
    }

    /** {@code view} is a {@link RefusedKind#view()} for that list, anything else for server errors; {@code same} is a row of the list whose address is meant. */
    @GetMapping(value = "/admin/error-logs", produces = MediaType.TEXT_HTML_VALUE)
    public String errorLogsPage(@RequestParam(required = false) String view,
                                @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                                @RequestParam(required = false) Long same,
                                @RequestParam(defaultValue = "1") int page, Model model) {
        var kind = RefusedKind.of(view);
        var period = errorLogs.period(from, to);
        var address = errorLogs.addressOf(kind.orElse(null), same);
        model.addAttribute("shownIp", errorLogs.shown(address));
        model.addAttribute("kinds", RefusedKind.values());
        model.addAttribute("kind", kind.orElse(null));
        model.addAttribute("period", period);
        if (kind.isPresent()) {
            AdminListPage.show(model, "addresses", page, number -> errorLogs.addresses(kind.get(), period, address, number));
        } else {
            AdminListPage.show(model, "errors", page, number -> errorLogs.serverErrors(period, address, number));
        }
        model.addAttribute("listUrl", "/admin/error-logs?" + kind.map(shown -> "view=" + shown.view() + "&").orElse("")
                + "from=" + period.from() + "&to=" + period.to() + (same == null ? "" : "&same=" + same));
        return "admin/error-logs";
    }
}
