package com.javaboard.controller.admin.attendance;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attendance.AttendanceAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The attendance screen: its settings. Who attended, and deleting a greeting, is on the members' page (user decision 2026-12-31). */
@AdminMenu(value = AttendanceAdminService.MENU, label = "출석체크", group = "회원", order = 37,
        icon = "M6.75 3v2.25M17.25 3v2.25M3 18.75V7.5a2.25 2.25 0 0 1 2.25-2.25h13.5A2.25 2.25 0 0 1 21 7.5v11.25m-18 0A2.25 2.25 0 0 0 5.25 21h13.5A2.25 2.25 0 0 0 21 18.75m-18 0v-7.5A2.25 2.25 0 0 1 5.25 9h13.5A2.25 2.25 0 0 1 21 11.25v7.5")
@AdminPage
public class AttendancePageController {

    private final AttendanceAdminService service;

    public AttendancePageController(AttendanceAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/attendance", produces = MediaType.TEXT_HTML_VALUE)
    public String attendance(Model model) {
        model.addAttribute("cards", service.cards());
        return "admin/attendance";
    }
}
