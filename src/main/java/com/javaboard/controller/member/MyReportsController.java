package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.report.MyReports;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** 신고 내역: the posts and comments the member reported and how they were handled (only while reporting is on). */
@SitePage
public class MyReportsController {

    private final MyReports reports;

    public MyReportsController(MyReports reports) {
        this.reports = reports;
    }

    @GetMapping("/my/reports")
    public String reports(@RequestParam(defaultValue = "1") int page,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        if (!reports.open()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var rows = reports.page(principal.getUserId(), page);
        model.addAttribute("reports", rows);
        model.addAttribute("nav", PageNavigation.of(rows.getNumber() + 1, rows.getTotalPages()));
        model.addAttribute("noSearch", ArticleSearch.NONE);
        return "my/reports";
    }
}
