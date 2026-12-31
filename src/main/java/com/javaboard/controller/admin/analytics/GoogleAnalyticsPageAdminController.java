package com.javaboard.controller.admin.analytics;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.google.GoogleAnalyticsRefusal;
import com.javaboard.service.analytics.google.GoogleAnalyticsScreen;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The numbers Google Analytics counted (visitors, posts, sources, devices, regions, hours), or how to connect to it. */
@AdminMenu(value = "google-analytics", label = "구글 애널리틱스", group = "통계", after = "visit-stats", order = 50,
        icon = "M10.5 6a7.5 7.5 0 1 0 7.5 7.5h-7.5V6Z|M13.5 10.5H21A7.5 7.5 0 0 0 13.5 3v7.5Z")
@AdminPage
public class GoogleAnalyticsPageAdminController {

    private final GoogleAnalyticsScreen screen;
    private final DisplayTime displayTime;

    public GoogleAnalyticsPageAdminController(GoogleAnalyticsScreen screen, DisplayTime displayTime) {
        this.screen = screen;
        this.displayTime = displayTime;
    }

    /** {@code days}: 7, 28 or 90. */
    @GetMapping(value = "/admin/google-analytics", produces = MediaType.TEXT_HTML_VALUE)
    public String googleAnalyticsPage(@RequestParam(required = false) Integer days, Model model) {
        var setup = screen.setup();
        model.addAttribute("setup", setup);
        if (setup.ready()) {
            try {
                var numbers = screen.numbers(setup.propertyId(), GoogleAnalyticsScreen.period(days));
                model.addAttribute("numbers", numbers.view());
                model.addAttribute("problem", numbers.problem());
                model.addAttribute("periods", GoogleAnalyticsScreen.PERIODS);
                model.addAttribute("readAt", displayTime.formatMinutes(numbers.view().readAt()));
                return "admin/google-analytics";
            } catch (GoogleAnalyticsRefusal refusal) {
                model.addAttribute("problem", refusal.getMessage());
            }
        }
        return "admin/google-analytics-setup";
    }
}
