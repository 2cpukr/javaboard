package com.javaboard.controller.admin.analytics;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.VisitStatsQueryService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The visitor statistics screen: today, yesterday, this month, all time, and a chosen month's days and its year. */
@AdminMenu(value = "visit-stats", label = "방문자 통계", group = "통계", order = 49,
        icon = "M3.75 3v11.25A2.25 2.25 0 0 0 6 16.5h2.25M3.75 3h-1.5m1.5 0h16.5m0 0h1.5m-1.5 0v11.25A2.25 2.25 0 0 1 18 16.5h-2.25m-7.5 0h7.5m-7.5 0-1 3m8.5-3 1 3m0 0 .5 1.5m-.5-1.5h-9.5m0 0-.5 1.5M9 11.25v1.5M12 9v3.75m3-6v6.75")
@AdminPage
public class VisitStatsPageAdminController {

    private final VisitStatsQueryService visits;

    public VisitStatsPageAdminController(VisitStatsQueryService visits) {
        this.visits = visits;
    }

    @GetMapping(value = "/admin/visit-stats", produces = MediaType.TEXT_HTML_VALUE)
    public String visitStatsPage(@RequestParam(required = false) String month, Model model) {
        model.addAttribute("stats", visits.stats(month));
        return "admin/visit-stats";
    }

}
