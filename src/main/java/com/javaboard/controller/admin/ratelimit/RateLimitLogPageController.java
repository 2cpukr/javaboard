package com.javaboard.controller.admin.ratelimit;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.WebRateLimit;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.LogPersonalViewService;
import com.javaboard.service.member.MemberMask;
import com.javaboard.service.ratelimit.RateLimitLogFilter;
import com.javaboard.service.ratelimit.RateLimitLogQueryService;
import com.javaboard.service.settings.AppliedLimitList;
import com.javaboard.service.settings.SettingLinks;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDate;

/**
 * The throttling records: the limits in force now, then each time an address went over one, narrowed by limit,
 * days and address (read only).
 */
@AdminMenu(value = RateLimitLogQueryService.MENU, label = "스로틀링", group = "차단", order = 23,
        icon = "M3.75 13.5l10.5-11.25L12 10.5h8.25L9.75 21.75 12 13.5H3.75Z")
@AdminPage
public class RateLimitLogPageController {

    private final RateLimitLogQueryService rateLimits;
    private final AppliedLimitList limits;
    private final SettingLinks settingLinks;
    private final LogPersonalViewService personal;

    public RateLimitLogPageController(RateLimitLogQueryService rateLimits, AppliedLimitList limits,
                                      SettingLinks settingLinks, LogPersonalViewService personal) {
        this.rateLimits = rateLimits;
        this.limits = limits;
        this.settingLinks = settingLinks;
        this.personal = personal;
    }

    /**
     * {@code area} is a limit's name; {@code ip} is a typed address and {@code same} a record whose address is meant
     * ({@link RateLimitLogFilter}); {@code alert} is an admin alert whose cause is meant.
     */
    @GetMapping(value = "/admin/rate-limits", produces = MediaType.TEXT_HTML_VALUE)
    public String rateLimitsPage(@RequestParam(required = false) String area,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                 @RequestParam(required = false) String ip, @RequestParam(required = false) Long same,
                                 @RequestParam(required = false) Long alert,
                                 @RequestParam(defaultValue = "1") int page, Model model) {
        var filter = alert == null ? rateLimits.filter(RateLimitLogFilter.area(area), from, to, ip, same) : rateLimits.causeOf(alert);
        var address = rateLimits.address(filter);
        rateLimits.writePending();
        model.addAttribute("filter", filter);
        model.addAttribute("areas", RateLimitArea.values());
        model.addAttribute("shownIp", filter.same() == null ? address : MemberMask.ip(address));
        model.addAttribute("limits", limits.now());
        model.addAttribute("settingTab", settingLinks.tab(WebRateLimit.ALL_KEY));
        AdminListPage.show(model, "records", page, number -> rateLimits.page(filter, address, number));
        return "admin/rate-limits";
    }

    /** The row's "개인정보 보기": its IP and nickname whole, audited and limited. */
    @PostMapping(value = "/api/admin/rate-limits/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show(RateLimitLogQueryService.MENU, id, rateLimits::personal);
    }
}
