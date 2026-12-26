package com.javaboard.controller.admin.account;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.admin.AdminUserService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = "users", label = "관리자 관리", group = "관리자", order = 70,
        icon = "M15 19.128a9.38 9.38 0 0 0 2.625.372 9.337 9.337 0 0 0 4.121-.952 4.125 4.125 0 0 0-7.533-2.493M15 19.128v-.003c0-1.113-.285-2.16-.786-3.07M15 19.128v.106A12.318 12.318 0 0 1 8.624 21c-2.331 0-4.512-.645-6.374-1.766l-.001-.109a6.375 6.375 0 0 1 11.964-3.07M12 6.375a3.375 3.375 0 1 1-6.75 0 3.375 3.375 0 0 1 6.75 0Zm8.25 2.25a2.625 2.625 0 1 1-5.25 0 2.625 2.625 0 0 1 5.25 0Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class AdminUserPageController {

    private final AdminUserService service;

    public AdminUserPageController(AdminUserService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/users", produces = MediaType.TEXT_HTML_VALUE)
    public String users(Model model, Authentication authentication) {
        model.addAttribute("users", service.findAll());
        // Only used to show or hide controls; the API and service check the role again.
        boolean superAdmin = hasAuthority(authentication, AdminRole.SUPER_ADMIN.authority());
        model.addAttribute("canManage", superAdmin);
        // Shown in the notice so it is clear which account and role the session is using.
        model.addAttribute("currentRole", superAdmin ? AdminRole.SUPER_ADMIN.name()
                : hasAuthority(authentication, AdminRole.ADMIN.authority()) ? AdminRole.ADMIN.name() : "USER");
        model.addAttribute("currentAdminId", authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? principal.getAdminUserId() : null);
        return "admin/users";
    }

    private static boolean hasAuthority(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream().anyMatch(granted -> authority.equals(granted.getAuthority()));
    }
}
