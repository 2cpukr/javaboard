package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.member.signin.SignInHistory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 로그인 기록 전체 보기: every sign-in and failed attempt of the last 90 days, a page at a time ("전체 보기" on the member page). */
@SitePage
public class MySignInsController {

    private final SignInHistory signIns;

    public MySignInsController(SignInHistory signIns) {
        this.signIns = signIns;
    }

    @GetMapping("/my/sign-ins")
    public String signIns(@RequestParam(defaultValue = "1") int page,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        var rows = signIns.page(principal.getUserId(), page);
        model.addAttribute("signIns", rows);
        model.addAttribute("nav", PageNavigation.of(rows.getNumber() + 1, rows.getTotalPages()));
        model.addAttribute("noSearch", ArticleSearch.NONE);
        return "my/sign-ins";
    }
}
