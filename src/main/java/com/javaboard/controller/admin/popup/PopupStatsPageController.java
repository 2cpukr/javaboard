package com.javaboard.controller.admin.popup;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.popup.PopupCounter;
import com.javaboard.service.popup.PopupStatsQueryService;
import com.javaboard.service.popup.PopupStatsRetention;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

@AdminMenu(value = PopupStatsQueryService.MENU, label = "팝업 통계", group = "팝업", order = 60,
        icon = "M3 13.125C3 12.504 3.504 12 4.125 12h2.25c.621 0 1.125.504 1.125 1.125v6.75C7.5 20.496 6.996 21 6.375 21h-2.25A1.125 1.125 0 0 1 3 19.875v-6.75ZM9.75 8.625c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125v11.25c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V8.625ZM16.5 4.125c0-.621.504-1.125 1.125-1.125h2.25C20.496 3 21 3.504 21 4.125v15.75c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V4.125Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class PopupStatsPageController {

    private final PopupStatsQueryService stats;
    private final LogRetention retention;
    private final PopupCounter counter;

    public PopupStatsPageController(PopupStatsQueryService stats, LogRetention retention, PopupCounter counter) {
        this.stats = stats;
        this.retention = retention;
        this.counter = counter;
    }

    @GetMapping(value = "/admin/popup-stats", produces = MediaType.TEXT_HTML_VALUE)
    public String popupStats(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                             @RequestParam(required = false) Long popup,
                             @RequestParam(required = false) String q, Model model) {
        model.addAttribute("stats", stats.stats(from, to, popup, q));
        model.addAttribute("retentionMonths", retention.months(PopupStatsRetention.KEY));
        model.addAttribute("flushSeconds", counter.flushSeconds());
        return "admin/popup-stats";
    }
}
