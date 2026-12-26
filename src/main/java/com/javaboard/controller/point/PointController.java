package com.javaboard.controller.point;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.point.PointQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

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
}
