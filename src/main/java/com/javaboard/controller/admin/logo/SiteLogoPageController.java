package com.javaboard.controller.admin.logo;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.logo.SiteLogoAdminService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = SiteLogoAdminService.MENU, label = "로고 관리", group = "사이트", order = 13,
        icon = "M3.75 6.75h16.5v10.5H3.75V6.75ZM6.75 14.25l2.25-3 1.5 1.875 1.125-1.125 1.875 2.25M15.75 10.5h1.5M15.75 13.5h1.5")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class SiteLogoPageController {

    private final SiteLogoAdminService logos;

    public SiteLogoPageController(SiteLogoAdminService logos) {
        this.logos = logos;
    }

    @GetMapping(value = "/admin/site-logos", produces = MediaType.TEXT_HTML_VALUE)
    public String list(Model model) {
        model.addAttribute("logos", logos.findAll());
        model.addAttribute("ownLogo", logos.own());
        model.addAttribute("maxImageBytes", SiteLogoAdminService.MAX_BYTES);
        return "admin/site-logos";
    }
}
