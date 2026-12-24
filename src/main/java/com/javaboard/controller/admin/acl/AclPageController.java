package com.javaboard.controller.admin.acl;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.acl.AclOverviewService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The permission overview of member resources; editing opens the same permission table as the owning screens. */
@AdminMenu(value = AclOverviewService.MENU, label = "권한 관리", group = "회원", order = 32,
        icon = "M9 12.75 11.25 15 15 9.75m-3-7.036A11.959 11.959 0 0 1 3.598 6 11.99 11.99 0 0 0 3 9.749c0 5.592 3.824 10.29 9 11.623 5.176-1.332 9-6.03 9-11.622 0-1.31-.21-2.571-.598-3.751h-.152c-3.196 0-6.1-1.248-8.25-3.285Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class AclPageController {

    private final AclOverviewService service;

    public AclPageController(AclOverviewService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/acl", produces = MediaType.TEXT_HTML_VALUE)
    public String overview(@RequestParam(required = false) String subject, @RequestParam(required = false) String member,
                           Model model) {
        model.addAttribute("overview", service.overview(subject, member));
        return "admin/acl-overview";
    }
}
