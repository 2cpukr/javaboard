package com.javaboard.controller.admin.attendance;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attendance.AttendanceAdminService;
import com.javaboard.service.member.LogPersonalViewService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/** The attendance screen: its settings and one day's greetings, which administrators may delete. */
@AdminMenu(value = AttendanceAdminService.MENU, label = "출석체크", group = "회원", order = 37,
        icon = "M6.75 3v2.25M17.25 3v2.25M3 18.75V7.5a2.25 2.25 0 0 1 2.25-2.25h13.5A2.25 2.25 0 0 1 21 7.5v11.25m-18 0A2.25 2.25 0 0 0 5.25 21h13.5A2.25 2.25 0 0 0 21 18.75m-18 0v-7.5A2.25 2.25 0 0 1 5.25 9h13.5A2.25 2.25 0 0 1 21 11.25v7.5")
@AdminPage
public class AttendancePageController {

    private final AttendanceAdminService service;
    private final LogPersonalViewService personal;

    public AttendancePageController(AttendanceAdminService service, LogPersonalViewService personal) {
        this.service = service;
        this.personal = personal;
    }

    @GetMapping(value = "/admin/attendance", produces = MediaType.TEXT_HTML_VALUE)
    public String attendance(@RequestParam(required = false) String date,
                             @RequestParam(defaultValue = "1") int page, Model model) {
        var view = service.view(date);
        model.addAttribute("attendance", view);
        model.addAttribute("cards", service.cards());
        AdminListPage.show(model, "rows", page, number -> service.rows(view.date(), number));
        return "admin/attendance";
    }

    /** The row's "개인정보 보기": its nickname and username whole, audited and limited. */
    @PostMapping(value = "/api/admin/attendance/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show(AttendanceAdminService.MENU, id, service::personal);
    }
}
