package com.javaboard.controller.admin.analytics;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.AppTrafficQueryService;
import com.javaboard.service.analytics.AppUseQueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/**
 * The app statistics screen: who used the Android and iPhone apps and which screens they opened, or
 * ({@code view=traffic}) the apps' requests and the bytes sent to them, day by day.
 */
@AdminMenu(value = "app-traffic", label = "앱 통계", group = "통계", order = 51,
        icon = "M10.5 1.5H8.25A2.25 2.25 0 0 0 6 3.75v16.5a2.25 2.25 0 0 0 2.25 2.25h7.5A2.25 2.25 0 0 0 18 20.25V3.75a2.25 2.25 0 0 0-2.25-2.25H13.5m-3 0V3h3V1.5m-3 0h3m-3 18.75h3")
@AdminPage
public class AppTrafficPageAdminController {

    private static final String TRAFFIC = "traffic";

    private final AppUseQueryService use;
    private final AppTrafficQueryService traffic;

    public AppTrafficPageAdminController(AppUseQueryService use, AppTrafficQueryService traffic) {
        this.use = use;
        this.traffic = traffic;
    }

    /** {@code from} and {@code to} are days, both included. */
    @GetMapping(value = "/admin/app-traffic", produces = MediaType.TEXT_HTML_VALUE)
    public String appTrafficPage(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                 @RequestParam(required = false) String view,
                                 Model model) {
        if (TRAFFIC.equals(view)) {
            model.addAttribute("traffic", traffic.traffic(from, to));
            return "admin/app-traffic";
        }
        model.addAttribute("use", use.use(from, to));
        return "admin/app-use";
    }
}
