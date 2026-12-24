package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.MyBoardActivityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * The member's own pages: 마이페이지 ({@code /my}, {@code templates/my/home.html}) gathers the newest posts, comments and
 * scraps and the account in four boxes; each leads to its own page, the account's to 내 정보 ({@code /my/profile},
 * {@link MyInfoPage}). Only signed-in members reach them ({@code MemberAuthorizationManager}).
 */
@SitePage
@RequestMapping("/my")
public class MyPageController {

    /** The rows of a box; a phone shows the first three (my-page.css). */
    static final int NEWEST = 5;

    private final MyBoardActivityService activity;
    private final MyInfoPage info;

    public MyPageController(MyBoardActivityService activity, MyInfoPage info) {
        this.activity = activity;
        this.info = info;
    }

    @GetMapping
    public String home(@AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        model.addAttribute("newest", activity.newest(authentication, principal.getUserId(), NEWEST));
        info.summary(principal.getUserId(), model);
        return "my/home";
    }

    @GetMapping("/profile")
    public String info(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request, Model model) {
        return info.show(principal, request, model);
    }
}
