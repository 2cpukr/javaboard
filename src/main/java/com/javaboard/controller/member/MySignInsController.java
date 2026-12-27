package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.app.OtherSignIns;
import com.javaboard.service.app.SignInDevices;
import com.javaboard.service.member.signin.SignInHistory;
import jakarta.servlet.http.HttpSession;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Optional;

/**
 * 로그인 기록: where the member is signed in now, with 로그아웃 for each and for all the others, over every sign-in and failed
 * attempt of the last 90 days, a page at a time (the devices on the first). 내 정보 shows the latest one and leads here.
 */
@SitePage
public class MySignInsController {

    private final SignInHistory signIns;
    private final OtherSignIns others;
    private final SignInDevices devices;

    public MySignInsController(SignInHistory signIns, OtherSignIns others, SignInDevices devices) {
        this.devices = devices;
        this.signIns = signIns;
        this.others = others;
    }

    @GetMapping("/my/sign-ins")
    public String signIns(@RequestParam(defaultValue = "1") int page,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, HttpSession session,
                          Model model) {
        var rows = signIns.page(principal.getUserId(), page);
        model.addAttribute("signIns", rows);
        model.addAttribute("devices", rows.getNumber() == 0
                ? devices.list(principal.getUserId(), SignInDevices.web(session.getId())) : List.of());
        model.addAttribute("nav", PageNavigation.of(rows.getNumber() + 1, rows.getTotalPages()));
        model.addAttribute("noSearch", ArticleSearch.NONE);
        return "my/sign-ins";
    }

    @PostMapping("/my/sign-ins/end-others")
    public String endOthers(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpSession session) {
        others.end(principal.getUserId(), session.getId());
        return "redirect:/my/sign-ins?othersSignedOut";
    }

    /** Ends one; ended meanwhile, the page says so. */
    @PostMapping("/my/sign-ins/end")
    public String end(@RequestParam String device, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                      HttpSession session) {
        boolean ended = devices.end(principal.getUserId(), device, SignInDevices.web(session.getId()));
        return "redirect:/my/sign-ins?" + (ended ? "signedOut" : "gone");
    }

    /** The latest one, in red with the reason when it failed. */
    @Component
    @Order(20)
    static class Line implements MyInfoLine {

        private final SignInHistory signIns;

        Line(SignInHistory signIns) {
            this.signIns = signIns;
        }

        @Override
        public Optional<MyInfoLine.Line> of(Long userId) {
            var latest = signIns.latest(userId);
            // Without the year and the seconds: 12-15 17:00.
            var time = latest.map(entry -> entry.time().substring(5, 16)).orElse("없음");
            var detail = latest.map(entry -> entry.success() ? entry.browser() : entry.result()).orElse(null);
            return Optional.of(new MyInfoLine.Line("my-sign-ins-link", "로그인 기록", time, detail, "/my/sign-ins",
                    latest.isPresent() && !latest.get().success()));
        }
    }
}
