package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.report.MyReports;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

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

    /** How many the member made; none, no line. The name says whose they are: nobody is told of being reported. */
    @Component
    @Order(30)
    static class Line implements MyInfoLine {

        private final MyReports reports;

        Line(MyReports reports) {
            this.reports = reports;
        }

        @Override
        public Optional<MyInfoLine.Line> of(Long userId) {
            long made = reports.count(userId);
            return made == 0 ? Optional.empty()
                    : Optional.of(new MyInfoLine.Line("my-reports-link", "내 신고", String.format("%,d건", made), "/my/reports"));
        }
    }
}
