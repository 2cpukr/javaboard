package com.javaboard.controller.admin.attacklog;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attacklog.AttackLogQueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/**
 * "공격 시도": the client addresses whose requests looked like attacks over a period of days, with what they tried, for
 * an administrator who looks now and then and decides whether to block one (user decision 2027-01-01: no alerts).
 */
@AdminMenu(value = AttackLogQueryService.MENU, label = "공격 시도", group = "차단", order = 25, after = "reports",
        icon = "M12 12.75c1.148 0 2.278.08 3.383.237 1.037.146 1.866.966 1.866 2.013 0 3.728-2.35 6.75-5.25 6.75S6.75 18.728 6.75 15c0-1.046.83-1.867 1.866-2.013A24.204 24.204 0 0 1 12 12.75Zm0 0c2.883 0 5.647.508 8.207 1.44a23.91 23.91 0 0 1-1.152 6.06M12 12.75c-2.883 0-5.647.508-8.208 1.44.125 2.104.52 4.136 1.153 6.06M12 12.75a2.25 2.25 0 0 0 2.248-2.354M12 12.75a2.25 2.25 0 0 1-2.248-2.354M12 8.25c.995 0 1.971-.08 2.922-.236.403-.066.74-.358.795-.762a3.778 3.778 0 0 0-.399-2.25M12 8.25c-.995 0-1.97-.08-2.922-.236-.402-.066-.74-.358-.795-.762a3.734 3.734 0 0 1 .4-2.253M12 8.25a2.25 2.25 0 0 0-2.248 2.146M12 8.25a2.25 2.25 0 0 1 2.248 2.146M8.683 5a6.032 6.032 0 0 1-1.155-1.002c.07-.63.27-1.222.574-1.747m.581 2.749A3.75 3.75 0 0 1 15.318 5m0 0c.427-.283.815-.62 1.155-.999a4.471 4.471 0 0 0-.575-1.752M4.921 6a24.048 24.048 0 0 0-.392 3.314c1.668.546 3.416.914 5.223 1.082M19.08 6c.205 1.08.337 2.187.392 3.314a23.882 23.882 0 0 1-5.223 1.082")
@AdminPage
public class AttackLogPageController {

    private final AttackLogQueryService attacks;

    public AttackLogPageController(AttackLogQueryService attacks) {
        this.attacks = attacks;
    }

    /** {@code same} is a row of the list whose address is meant. */
    @GetMapping(value = "/admin/attack-logs", produces = MediaType.TEXT_HTML_VALUE)
    public String attackLogsPage(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                 @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                                 @RequestParam(required = false) Long same,
                                 @RequestParam(defaultValue = "1") int page, Model model) {
        var period = attacks.period(from, to);
        var address = attacks.addressOf(same);
        model.addAttribute("shownIp", attacks.shown(address));
        model.addAttribute("period", period);
        AdminListPage.show(model, "addresses", page, number -> attacks.addresses(period, address, number));
        model.addAttribute("listUrl", "/admin/attack-logs?from=" + period.from() + "&to=" + period.to()
                + (same == null ? "" : "&same=" + same));
        return "admin/attack-logs";
    }
}
