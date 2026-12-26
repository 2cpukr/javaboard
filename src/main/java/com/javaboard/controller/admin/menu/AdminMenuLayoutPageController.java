package com.javaboard.controller.admin.menu;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.admin.AdminUserService;
import com.javaboard.service.admin.menu.AdminSidebar;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The admin menu screen: the sidebar's groups and menus side by side, arranged by super administrators, who also give
 * each administrator their menus there ({@code /api/admin/users/{id}/menu-permissions}). The menus that
 * always stay above the groups are not listed.
 */
@AdminMenu(value = "menus", label = "메뉴 관리", superAdminOnly = true, order = 1,
        icon = "M3.75 6.75h16.5M3.75 12h16.5m-16.5 5.25h16.5")
@AdminPage
@PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
public class AdminMenuLayoutPageController {

    private final AdminSidebar sidebar;
    private final AdminUserService admins;

    public AdminMenuLayoutPageController(AdminSidebar sidebar, AdminUserService admins) {
        this.sidebar = sidebar;
        this.admins = admins;
    }

    @GetMapping(value = "/admin/menus", produces = MediaType.TEXT_HTML_VALUE)
    public String menus(Model model) {
        var hidden = sidebar.hidden();
        var arranged = sidebar.sections().stream().map(section -> section.only(menu -> !menu.startingGroup().isEmpty())).toList();
        var shown = arranged.stream().map(section -> section.only(menu -> !hidden.contains(menu.key()))).toList();
        model.addAttribute("ungrouped", shown.getFirst().menus());
        model.addAttribute("groups", shown.subList(1, shown.size()));
        model.addAttribute("hiddenMenus", arranged.stream().flatMap(section -> section.menus().stream())
                .filter(menu -> hidden.contains(menu.key())).toList());
        // Whose permissions can be set here: everyone but super administrators, who have every menu.
        model.addAttribute("admins", admins.findAll().stream().filter(admin -> !admin.protectedAccount()).toList());
        return "admin/menus";
    }
}
