package com.javaboard.controller.point;

import com.javaboard.controller.member.MyInfoLine;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.point.PointQueryService;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Optional;

/** The member's points ({@code /my/points}, members only): balance, what expires soon, and the history. */
@SitePage
public class PointController {

    private final PointQueryService points;

    public PointController(PointQueryService points) {
        this.points = points;
    }

    @GetMapping("/my/points")
    public String points(@RequestParam(defaultValue = "1") int page,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        var view = points.memberPage(principal.getUserId(), page);
        model.addAttribute("points", view);
        model.addAttribute("nav", PageNavigation.of(view.rows().getNumber() + 1, view.rows().getTotalPages()));
        model.addAttribute("noSearch", ArticleSearch.NONE);
        // The other pages of 마이페이지 are for members only.
        model.addAttribute("memberPages", principal.getAdminUserId() == null);
        return "my/points";
    }

    /** The balance on 내 정보, while the point system is on. */
    @Component
    @Order(10)
    static class Line implements MyInfoLine {

        private final PointAdvice points;

        Line(PointAdvice points) {
            this.points = points;
        }

        @Override
        public Optional<MyInfoLine.Line> of(Long userId) {
            return points.balance(userId).map(balance ->
                    new MyInfoLine.Line("my-points-link", "포인트", String.format("%,d점", balance), "/my/points"));
        }
    }
}
