package com.javaboard.controller.admin.point;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.point.PointQueryService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

/** The point screen: every member's point history newest first (of one member and/or board), and giving points. */
@AdminMenu(value = PointQueryService.MENU, label = "포인트", group = "회원", order = 33,
        icon = "M12 6v12m-3-2.818.879.659c1.171.879 3.07.879 4.242 0 1.172-.879 1.172-2.303 0-3.182C13.536 12.219 12.768 12 12 12c-.725 0-1.45-.22-2.003-.659-1.106-.879-1.106-2.303 0-3.182s2.9-.879 4.006 0l.415.33M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z")
@AdminPage
public class PointPageController {

    private final PointQueryService points;

    public PointPageController(PointQueryService points) {
        this.points = points;
    }

    /**
     * The "포인트" link of the member list: that member's point history. By id, so the list (which masks usernames)
     * does not carry the usernames in its links; the point screen shows the username as before.
     */
    @GetMapping("/admin/points/members/{id}")
    public String memberPoints(@PathVariable Long id) {
        var username = points.usernameOf(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
        return "redirect:" + UriComponentsBuilder.fromPath("/admin/points").queryParam("member", username)
                .encode().build().toUriString();
    }

    /** {@code member} (username, exact) and {@code board} filter; {@code page} is 1-based. */
    @GetMapping(value = "/admin/points", produces = MediaType.TEXT_HTML_VALUE)
    public String pointsPage(@RequestParam(required = false) String member, @RequestParam(required = false) Long board,
                             @RequestParam(defaultValue = "1") int page, Model model) {
        var filter = points.filter(member, board);
        AdminListPage.show(model, "rows", page, number -> points.adminPage(filter, number));
        model.addAttribute("filter", filter);
        model.addAttribute("totals", points.totals(filter));
        model.addAttribute("boards", points.boards());
        var url = UriComponentsBuilder.fromPath("/admin/points");
        if (!filter.username().isEmpty()) {
            url.queryParam("member", filter.username());
        }
        if (board != null) {
            url.queryParam("board", board);
        }
        model.addAttribute("listUrl", url.encode().build().toUriString());
        return "admin/points";
    }
}
