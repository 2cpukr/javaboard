package com.javaboard.controller.admin.menu;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.admin.menu.AdminSidebar;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The admin menu screen: the sidebar's groups and menus in order, arranged by super administrators. */
@AdminMenu(value = "menus", label = "메뉴 관리", superAdminOnly = true, order = 1,
        icon = "M3.75 6.75h16.5M3.75 12h16.5m-16.5 5.25h16.5")
@AdminPage
@PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
public class AdminMenuLayoutPageController {

    private final AdminSidebar sidebar;

    public AdminMenuLayoutPageController(AdminSidebar sidebar) {
        this.sidebar = sidebar;
    }

    @GetMapping(value = "/admin/menus", produces = MediaType.TEXT_HTML_VALUE)
    public String menus(Model model) {
        model.addAttribute("sections", sidebar.sections());
        return "admin/menus";
    }
}
