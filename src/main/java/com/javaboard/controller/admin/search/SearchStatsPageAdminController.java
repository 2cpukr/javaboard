package com.javaboard.controller.admin.search;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.search.SearchStatsQueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/** The search statistics screen: popular board search keywords and the newest searches of a period. */
@AdminMenu(value = SearchStatsQueryService.MENU, label = "검색어 통계", group = "통계", order = 52,
        icon = "m21 21-5.197-5.197m0 0A7.5 7.5 0 1 0 5.196 5.196a7.5 7.5 0 0 0 10.607 10.607Z")
@AdminPage
public class SearchStatsPageAdminController {

    private final SearchStatsQueryService stats;

    public SearchStatsPageAdminController(SearchStatsQueryService stats) {
        this.stats = stats;
    }

    @GetMapping(value = "/admin/search-stats", produces = MediaType.TEXT_HTML_VALUE)
    public String searchStats(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                              @RequestParam(required = false) Long board, Model model) {
        model.addAttribute("stats", stats.stats(from, to, board));
        return "admin/search-stats";
    }
}
