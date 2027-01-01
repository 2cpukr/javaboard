package com.javaboard.controller.admin.analytics;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.google.GoogleAnalyticsAccount;
import com.javaboard.service.analytics.google.GoogleAnalyticsAccount.Outcome;
import com.javaboard.service.analytics.google.GoogleAnalyticsRefusal;
import com.javaboard.service.analytics.google.GoogleAnalyticsScreen;
import com.javaboard.service.settings.DisplayTime;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The numbers Google Analytics counted (visitors, posts, sources, devices, regions, hours), or how to connect to it. */
@AdminMenu(value = "google-analytics", label = "구글 애널리틱스", group = "통계", after = "visit-stats", order = 50,
        icon = "M10.5 6a7.5 7.5 0 1 0 7.5 7.5h-7.5V6Z|M13.5 10.5H21A7.5 7.5 0 0 0 13.5 3v7.5Z")
@AdminPage
public class GoogleAnalyticsPageAdminController {

    private static final String PAGE = "/admin/google-analytics";

    private final GoogleAnalyticsScreen screen;
    private final GoogleAnalyticsAccount account;
    private final GoogleAnalyticsTrip trip;
    private final DisplayTime displayTime;

    public GoogleAnalyticsPageAdminController(GoogleAnalyticsScreen screen, GoogleAnalyticsAccount account,
                                              GoogleAnalyticsTrip trip, DisplayTime displayTime) {
        this.screen = screen;
        this.account = account;
        this.trip = trip;
        this.displayTime = displayTime;
    }

    /** {@code days}: 7, 28 or 90; {@code choose}: another property instead of the numbers; {@code outcome}: of a trip to Google. */
    @GetMapping(value = PAGE, produces = MediaType.TEXT_HTML_VALUE)
    public String googleAnalyticsPage(@RequestParam(required = false) Integer days, @RequestParam(defaultValue = "false") boolean choose,
                                      @RequestParam(required = false) String outcome, HttpServletRequest request, Model model) {
        var setup = screen.setup();
        model.addAttribute("setup", setup);
        model.addAttribute("connectProblem", Outcome.problemOf(outcome));
        String problem = null;
        if (setup.ready() && !choose) {
            try {
                var numbers = screen.numbers(setup.propertyId(), GoogleAnalyticsScreen.period(days));
                model.addAttribute("numbers", numbers.view());
                model.addAttribute("problem", numbers.problem());
                model.addAttribute("periods", GoogleAnalyticsScreen.PERIODS);
                model.addAttribute("readAt", displayTime.formatMinutes(numbers.view().readAt()));
                return "admin/google-analytics";
            } catch (GoogleAnalyticsRefusal refusal) {
                problem = refusal.getMessage();
            }
        }
        model.addAttribute("callback", trip.callback(request));
        boolean lost = false;
        if (setup.connected()) {
            try {
                model.addAttribute("properties", screen.properties());
            } catch (GoogleAnalyticsRefusal refusal) {
                lost = refusal instanceof GoogleAnalyticsRefusal.Disconnected;
                problem = lost || problem == null ? refusal.getMessage() : problem;
            }
        }
        model.addAttribute("lost", lost);
        model.addAttribute("problem", problem);
        return "admin/google-analytics-setup";
    }

    /** Where Google sends the administrator back to, with a {@code code} once the account was allowed. */
    @GetMapping(GoogleAnalyticsTrip.CALLBACK)
    public String back(@RequestParam(required = false) String code, @RequestParam(required = false) String state,
                       HttpServletRequest request) {
        var outcome = trip.finish(request, state) ? account.connect(code, trip.callback(request)) : Outcome.EXPIRED;
        return "redirect:" + PAGE + (outcome == Outcome.CONNECTED ? "" : "?outcome=" + outcome);
    }
}
