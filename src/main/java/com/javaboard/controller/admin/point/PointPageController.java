package com.javaboard.controller.admin.point;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.LogPersonalViewService;
import com.javaboard.service.point.PointQueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.util.Optional;

/** The point screen: every member's point history newest first (of one member and/or board), and giving points. */
@AdminMenu(value = PointQueryService.MENU, label = "포인트", group = "회원", order = 36,
        icon = "M12 6v12m-3-2.818.879.659c1.171.879 3.07.879 4.242 0 1.172-.879 1.172-2.303 0-3.182C13.536 12.219 12.768 12 12 12c-.725 0-1.45-.22-2.003-.659-1.106-.879-1.106-2.303 0-3.182s2.9-.879 4.006 0l.415.33M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z")
@AdminPage
public class PointPageController {

    private final PointQueryService points;
    private final LogPersonalViewService personal;

    public PointPageController(PointQueryService points, LogPersonalViewService personal) {
        this.points = points;
        this.personal = personal;
    }

    /**
     * {@code member} (nickname, exact) or {@code memberId} (the member list's link, which so carries no username) and
     * {@code board} and the days {@code from} to {@code to} filter; {@code page} is 1-based.
     */
    @GetMapping(value = "/admin/points", produces = MediaType.TEXT_HTML_VALUE)
    public String pointsPage(@RequestParam(required = false) String member, @RequestParam(required = false) Long memberId,
                             @RequestParam(required = false) Long board,
                             @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                             @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                             @RequestParam(defaultValue = "1") int page, Model model) {
        var filter = points.filter(member, memberId, board, from, to);
        var totals = points.totals(filter);
        long entries = totals != null ? totals.entries() : points.entries(filter);
        AdminListPage.show(model, "rows", page, number -> points.adminPage(filter, entries, number));
        model.addAttribute("filter", filter);
        model.addAttribute("totals", totals);
        model.addAttribute("entries", entries);
        model.addAttribute("boards", points.boards());
        var url = UriComponentsBuilder.fromPath("/admin/points");
        if (!filter.nickname().isEmpty()) {
            url.queryParam("member", filter.nickname());
        } else if (memberId != null) {
            url.queryParam("memberId", memberId);
        }
        if (board != null) {
            url.queryParam("board", board);
        }
        url.queryParamIfPresent("from", Optional.ofNullable(filter.from()));
        url.queryParamIfPresent("to", Optional.ofNullable(filter.to()));
        model.addAttribute("listUrl", url.encode().build().toUriString());
        return "admin/points";
    }

    /** The row's "개인정보 보기": its nickname whole, audited and limited. */
    @PostMapping(value = "/api/admin/points/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show(PointQueryService.MENU, id, points::personal);
    }
}
