package com.javaboard.controller.admin.marketing;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.marketing.MarketingViews;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.marketing.MarketingStatsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;

/** 발송 결과·통계: the mailings that ended with their totals, the members they could not reach, and one mailing with its failures. */
@AdminMenu(value = MarketingStatsService.MENU, label = "발송 결과·통계", group = "회원", order = 39, after = "marketing",
        icon = "M3 13.125C3 12.504 3.504 12 4.125 12h2.25c.621 0 1.125.504 1.125 1.125v6.75C7.5 20.496 6.996 21 6.375 21h-2.25A1.125 1.125 0 0 1 3 19.875v-6.75ZM9.75 8.625c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125v11.25c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V8.625ZM16.5 4.125c0-.621.504-1.125 1.125-1.125h2.25C20.496 3 21 3.504 21 4.125v15.75c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V4.125Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MarketingStatsPageController {

    private static final String PAGE = "/admin/" + MarketingStatsService.MENU;

    private final MarketingStatsService stats;

    public MarketingStatsPageController(MarketingStatsService stats) {
        this.stats = stats;
    }

    @GetMapping(value = PAGE, produces = MediaType.TEXT_HTML_VALUE)
    public String ended(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                        @RequestParam(required = false) String kind, @RequestParam(required = false) String q,
                        @RequestParam(defaultValue = "1") int page, Model model) {
        var search = searched(from, to, kind, q, PAGE, model);
        model.addAttribute("list", stats.ended(search, page));
        return "admin/marketing-stats";
    }

    @GetMapping(value = PAGE + "/failures", produces = MediaType.TEXT_HTML_VALUE)
    public String failures(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(required = false) String kind, @RequestParam(required = false) String q,
                           @RequestParam(defaultValue = "1") int page, Model model) {
        var search = searched(from, to, kind, q, PAGE + "/failures", model);
        model.addAttribute("failures", stats.failures(search, page));
        return "admin/marketing-stats";
    }

    @GetMapping(value = PAGE + "/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public String campaign(@PathVariable Long id, @RequestParam(defaultValue = "1") int page, Model model) {
        return campaign(stats, id, page, MarketingStatsService.MENU, model);
    }

    /** One mailing under the menu it was opened from. */
    static String campaign(MarketingStatsService stats, Long id, int page, String menu, Model model) {
        model.addAttribute("menu", menu);
        model.addAttribute("campaign", stats.campaign(id));
        model.addAttribute("html", stats.html(id));
        model.addAttribute("failures", stats.failures(id, page));
        model.addAttribute("listUrl", "/admin/" + menu + "/" + id);
        return "admin/marketing-campaign";
    }

    private MarketingViews.Search searched(LocalDate from, LocalDate to, String kind, String q, String path, Model model) {
        var search = stats.search(from, to, kind, q);
        model.addAttribute("search", search);
        model.addAttribute("totals", stats.totals(search));
        model.addAttribute("path", path);
        model.addAttribute("listUrl", UriComponentsBuilder.fromPath(path).queryParam("from", search.from()).queryParam("to", search.to())
                .queryParam("kind", search.kind()).queryParam("q", "{q}").encode().buildAndExpand(search.title()).toUriString());
        return search;
    }
}
