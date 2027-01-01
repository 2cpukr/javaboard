package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthTarget;
import com.javaboard.security.SignedInWith;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.service.app.OtherSignIns;
import com.javaboard.service.app.SignInDevices;
import com.javaboard.service.member.signin.SignInHistory;
import com.javaboard.service.member.signin.UserAgentSummary;
import com.javaboard.service.settings.DisplayTime;
import jakarta.servlet.http.HttpServletRequest;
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
 * attempt of the last 90 days, a page at a time (the devices on the first). 내 정보 lists the devices and leads here.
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
    public String endOthers(@RequestParam(defaultValue = "") String from, @AuthenticationPrincipal DatabaseUserPrincipal principal, HttpSession session) {
        others.end(principal.getUserId(), session.getId());
        return "redirect:" + page(from) + "?othersSignedOut";
    }

    /** The page it was pressed on ({@code from=info}: 내 정보). */
    private static String page(String from) {
        return from.equals("info") ? ReauthTarget.PAGE : "/my/sign-ins";
    }

    /** Ends one; ended meanwhile, that page says so. */
    @PostMapping("/my/sign-ins/end")
    public String end(@RequestParam String device, @RequestParam(defaultValue = "") String from, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                      HttpSession session) {
        boolean ended = devices.end(principal.getUserId(), device, SignInDevices.web(session.getId()));
        return "redirect:" + page(from) + "?" + (ended ? "signedOut" : "gone");
    }

    /**
     * The box 로그인한 기기 of 내 정보: where the member is signed in now, this browser first. AI apps are in the box AI.
     */
    @Component
    static class Devices implements MyInfoSection {

        private static final int SHOWN = 5;

        private final SignInDevices devices;
        private final SignInHistory signIns;
        private final HttpServletRequest request;

        Devices(SignInDevices devices, SignInHistory signIns, HttpServletRequest request) {
            this.devices = devices;
            this.signIns = signIns;
            this.request = request;
        }

        @Override
        public void show(Long userId, Model model) {
            var found = devices.list(userId, SignInDevices.web(request.getSession().getId())).stream()
                    .filter(device -> device.kind() != SignInDevices.Kind.AI).toList();
            model.addAttribute("myDevices", found.stream().limit(SHOWN).toList());
            model.addAttribute("moreDevices", Math.max(found.size() - SHOWN, 0));
            signIns.latest(userId).filter(entry -> !entry.success())
                    .ifPresent(failed -> model.addAttribute("failedSignIn", failed));
        }
    }

    /**
     * This sign-in: when, with what and in which browser, never another device's (user decision 2027-01-01). A failed
     * attempt after every sign-in of the account shows instead, in red with the reason.
     */
    @Component
    @Order(20)
    static class Line implements MyInfoLine {

        private final SignInHistory signIns;
        private final SocialProviders providers;
        private final DisplayTime displayTime;
        private final HttpServletRequest request;

        Line(SignInHistory signIns, SocialProviders providers, DisplayTime displayTime, HttpServletRequest request) {
            this.signIns = signIns;
            this.providers = providers;
            this.displayTime = displayTime;
            this.request = request;
        }

        @Override
        public boolean ownBox() {
            return true;
        }

        @Override
        public Optional<MyInfoLine.Line> of(Long userId) {
            var failed = signIns.latest(userId).filter(entry -> !entry.success());
            return Optional.of(failed.map(entry -> line(entry.time(), entry.result(), true)).orElseGet(this::thisOne));
        }

        private MyInfoLine.Line thisOne() {
            var signedIn = SignedInWith.of(request);
            var browser = UserAgentSummary.browser(request.getHeader("User-Agent"));
            var way = providers.signInLabel(signedIn.method());
            return line(displayTime.format(signedIn.at()), way == null ? browser : way + ", " + browser, false);
        }

        private static MyInfoLine.Line line(String time, String detail, boolean alert) {
            // Without the year and the seconds: 12-15 17:00.
            return new MyInfoLine.Line("my-sign-ins-link", "로그인 기록", time.substring(5, 16), detail, "/my/sign-ins", alert);
        }
    }
}
