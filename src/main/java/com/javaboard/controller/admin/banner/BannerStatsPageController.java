package com.javaboard.controller.admin.banner;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.banner.BannerStatsQueryService;
import com.javaboard.service.common.NameSearch;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

@AdminMenu(value = BannerStatsQueryService.MENU, label = "배너 통계", group = "배너", order = 64,
        icon = "M3 13.125C3 12.504 3.504 12 4.125 12h2.25c.621 0 1.125.504 1.125 1.125v6.75C7.5 20.496 6.996 21 6.375 21h-2.25A1.125 1.125 0 0 1 3 19.875v-6.75ZM9.75 8.625c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125v11.25c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V8.625ZM16.5 4.125c0-.621.504-1.125 1.125-1.125h2.25C20.496 3 21 3.504 21 4.125v15.75c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V4.125Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class BannerStatsPageController {

    private final BannerStatsQueryService stats;

    public BannerStatsPageController(BannerStatsQueryService stats) {
        this.stats = stats;
    }

    /** One banner's statistics ({@code banner}, its days in one {@code place}), or every banner's: when none is given, or others are searched for from there. */
    @GetMapping(value = "/admin/banner-stats", produces = MediaType.TEXT_HTML_VALUE)
    public String bannerStats(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                              @RequestParam(required = false) Long banner,
                              @RequestParam(required = false) String place,
                              @RequestParam(required = false) String group,
                              @RequestParam(required = false) String q, Model model) {
        boolean searched = NameSearch.text(group) != null || NameSearch.text(q) != null;
        var item = banner == null || searched ? null : stats.one(banner, from, to, place).orElse(null);
        if (item == null) {
            model.addAttribute("stats", stats.stats(from, to, group, q));
            model.addAttribute("daysChosen", from != null || to != null);
        } else {
            model.addAttribute("item", item);
            model.addAttribute("groups", stats.groupNames());
        }
        return "admin/banner-stats";
    }
}
