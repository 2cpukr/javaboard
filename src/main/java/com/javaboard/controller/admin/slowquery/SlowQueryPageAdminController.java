package com.javaboard.controller.admin.slowquery;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.slowquery.SlowQueryLog;
import com.javaboard.service.slowquery.SlowQueryQueryService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The slow query records screen: the statements the database cancelled (time limit, lock wait limit) and the ones
 * that took longer than the threshold, with how long, where they ran and who was signed in.
 */
@AdminMenu(value = SlowQueryQueryService.MENU, label = "느린 쿼리 기록", group = "감사 기록", order = 85, superAdminOnly = true,
        icon = "M12 6v6h4.5m4.5 0a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z")
@AdminPage
public class SlowQueryPageAdminController {

    private final SlowQueryQueryService slowQueries;

    public SlowQueryPageAdminController(SlowQueryQueryService slowQueries) {
        this.slowQueries = slowQueries;
    }

    /** {@code view} is {@code cancelled} or {@code slow}; anything else shows all. */
    @GetMapping(value = "/admin/slow-queries", produces = MediaType.TEXT_HTML_VALUE)
    public String slowQueriesPage(@RequestParam(required = false) String view, @RequestParam(defaultValue = "1") int page,
                                  Model model) {
        var shown = SlowQueryQueryService.View.of(view);
        slowQueries.writePending();
        model.addAttribute("view", shown.param());
        model.addAttribute("counts", slowQueries.counts());
        model.addAttribute("thresholdKey", SlowQueryLog.SLOW_KEY);
        AdminListPage.show(model, "queries", page, number -> slowQueries.page(shown, number));
        model.addAttribute("listUrl", "/admin/slow-queries" + (shown == SlowQueryQueryService.View.ALL ? "" : "?view=" + shown.param()));
        return "admin/slow-queries";
    }
}
