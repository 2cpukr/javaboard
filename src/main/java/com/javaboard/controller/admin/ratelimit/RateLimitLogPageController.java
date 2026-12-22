package com.javaboard.controller.admin.ratelimit;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.WebRateLimit;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.ratelimit.RateLimitLogQueryService;
import com.javaboard.service.settings.AppliedLimitList;
import com.javaboard.service.settings.SettingLinks;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * The throttling records: the limits in force now, then each time an address went over one, all or one address's (read
 * only).
 */
@AdminMenu(value = RateLimitLogQueryService.MENU, label = "스로틀링 기록", group = "감사 기록", order = 86,
        icon = "M3.75 13.5l10.5-11.25L12 10.5h8.25L9.75 21.75 12 13.5H3.75Z")
@AdminPage
public class RateLimitLogPageController {

    private final RateLimitLogQueryService rateLimits;
    private final AppliedLimitList limits;
    private final SettingLinks settingLinks;

    public RateLimitLogPageController(RateLimitLogQueryService rateLimits, AppliedLimitList limits,
                                      SettingLinks settingLinks) {
        this.rateLimits = rateLimits;
        this.limits = limits;
        this.settingLinks = settingLinks;
    }

    @GetMapping(value = "/admin/rate-limits", produces = MediaType.TEXT_HTML_VALUE)
    public String rateLimitsPage(@RequestParam(required = false) String ip, @RequestParam(defaultValue = "1") int page,
                                 Model model) {
        var address = ip == null || ip.isBlank() ? null : ip.strip();
        model.addAttribute("ip", address);
        model.addAttribute("limits", limits.now());
        model.addAttribute("settingTab", settingLinks.tab(WebRateLimit.ALL_KEY));
        AdminListPage.show(model, "records", page, number -> rateLimits.page(address, number));
        model.addAttribute("listUrl", address == null ? "/admin/rate-limits"
                : UriComponentsBuilder.fromPath("/admin/rate-limits").queryParam("ip", address).encode().toUriString());
        return "admin/rate-limits";
    }
}
