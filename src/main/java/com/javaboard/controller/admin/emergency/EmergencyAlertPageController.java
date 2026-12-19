package com.javaboard.controller.admin.emergency;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.emergency.EmergencyAlertAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** 긴급 알림: Telegram recipients, the alert kinds each gets, the 스로틀링 급증 rules and the latest alerts sent. */
@AdminMenu(value = EmergencyAlertAdminService.MENU, label = "긴급 알림", superAdminOnly = true, group = "관리자", order = 75,
        icon = "M14.857 17.082a23.848 23.848 0 0 0 5.454-1.31A8.967 8.967 0 0 1 18 9.75V9A6 6 0 0 0 6 9v.75a8.967 8.967 0 0 1-2.312 6.022c1.733.64 3.56 1.085 5.455 1.31m5.714 0a24.255 24.255 0 0 1-5.714 0m5.714 0a3 3 0 1 1-5.714 0M3.124 7.5A8.969 8.969 0 0 1 5.292 3m13.416 0a8.969 8.969 0 0 1 2.168 4.5")
@AdminPage
public class EmergencyAlertPageController {

    private final EmergencyAlertAdminService service;

    public EmergencyAlertPageController(EmergencyAlertAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/emergency-alerts", produces = MediaType.TEXT_HTML_VALUE)
    public String page(Model model) {
        model.addAttribute("overview", service.overview());
        return "admin/emergency-alerts";
    }
}
