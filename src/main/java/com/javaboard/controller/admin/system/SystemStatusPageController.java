package com.javaboard.controller.admin.system;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.SystemStatusService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Admin alerts to confirm, and what this server keeps in memory to write later, its scheduled jobs and how busy it is (read only). */
@AdminMenu(value = SystemStatusService.MENU, label = "시스템 상태", group = "관리자", order = 73,
        icon = "M3.75 3v11.25A2.25 2.25 0 0 0 6 16.5h2.25M3.75 3h-1.5m1.5 0h16.5m0 0h1.5m-1.5 0v11.25A2.25 2.25 0 0 1 18 16.5h-2.25m-7.5 0h7.5m-7.5 0-1 3m8.5-3 1 3m0 0 .5 1.5m-.5-1.5h-9.5m0 0-.5 1.5M9 11.25v1.5M12 9v3.75m3-6v6.75")
@AdminPage
public class SystemStatusPageController {

    private final SystemStatusService status;
    private final AdminAlerts alerts;

    public SystemStatusPageController(SystemStatusService status, AdminAlerts alerts) {
        this.status = status;
        this.alerts = alerts;
    }

    @GetMapping(value = "/admin/system-status", produces = MediaType.TEXT_HTML_VALUE)
    public String statusPage(Model model) {
        model.addAttribute("status", status.status());
        model.addAttribute("openAlerts", alerts.open());
        model.addAttribute("confirmedAlerts", alerts.confirmed());
        return "admin/system-status";
    }
}
