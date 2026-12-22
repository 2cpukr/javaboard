package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.app.OtherSignIns;
import com.javaboard.service.member.signin.SignInHistory;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 로그인 기록 전체 보기: every sign-in and failed attempt of the last 90 days, a page at a time ("전체 보기" on the member
 * page), and 다른 기기 모두 로그아웃 under the recent ones there.
 */
@SitePage
public class MySignInsController {

    private final SignInHistory signIns;
    private final OtherSignIns others;

    public MySignInsController(SignInHistory signIns, OtherSignIns others) {
        this.signIns = signIns;
        this.others = others;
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

    @PostMapping("/my/sign-ins/end-others")
    public String endOthers(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpSession session) {
        others.end(principal.getUserId(), session.getId());
        return "redirect:/my/profile?othersSignedOut#sign-in-history";
    }
}
