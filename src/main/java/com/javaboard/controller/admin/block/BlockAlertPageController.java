package com.javaboard.controller.admin.block;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.controller.admin.system.AdminAlertPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.system.AdminAlertLists;
import com.javaboard.service.system.AdminAlertPlace;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Alerts about blocking to confirm, then the latest confirmed ones. The system's own are on 시스템 알림. */
@AdminMenu(value = AdminAlertPlace.BLOCK_MENU, label = "차단 알림", group = "차단", order = 19,
        icon = "M14.857 17.082a23.848 23.848 0 0 0 5.454-1.31A8.967 8.967 0 0 1 18 9.75V9A6 6 0 0 0 6 9v.75a8.967 8.967 0 0 1-2.312 6.022c1.733.64 3.56 1.085 5.455 1.31m5.714 0a24.255 24.255 0 0 1-5.714 0m5.714 0a3 3 0 1 1-5.714 0")
@AdminPage
public class BlockAlertPageController {

    private final AdminAlertLists alerts;

    public BlockAlertPageController(AdminAlertLists alerts) {
        this.alerts = alerts;
    }

    @GetMapping(value = "/admin/block-alerts", produces = MediaType.TEXT_HTML_VALUE)
    public String alertsPage(Model model) {
        return AdminAlertPage.show(model, alerts, AdminAlertPlace.BLOCKS);
    }
}
