package com.javaboard.controller.admin.restriction;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.restriction.SiteRestrictionAdminService;
import com.javaboard.service.restriction.SiteRestrictions;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** 이용 제한: closing signing up, writing and members' signing in for a while, with one notice and one end. */
@AdminMenu(value = SiteRestrictionAdminService.MENU, label = "이용 제한", superAdminOnly = true, group = "사이트", order = 16,
        icon = "M14.25 9v6m-4.5 0V9M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z")
@AdminPage
public class RestrictionPageController {

    private final SiteRestrictionAdminService service;

    public RestrictionPageController(SiteRestrictionAdminService service) {
        this.service = service;
    }

    @GetMapping(value = SiteRestrictions.PAGE, produces = MediaType.TEXT_HTML_VALUE)
    public String restrictions(Model model) {
        model.addAttribute("restrictions", service.view());
        return "admin/restrictions";
    }
}
