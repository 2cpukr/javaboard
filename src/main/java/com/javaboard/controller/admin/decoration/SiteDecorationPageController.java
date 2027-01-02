package com.javaboard.controller.admin.decoration;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.decoration.SiteDecorationRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.VisitorSamples;
import com.javaboard.service.decoration.SiteDecorationAdminService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = SiteDecorationAdminService.MENU, label = "명절 장식", group = "사이트", order = 14,
        icon = "M3.75 4.5h16.5v3.75H3.75V4.5ZM6 8.25v4.5m12-4.5v4.5M3.75 15a2.25 2.25 0 1 0 4.5 0 2.25 2.25 0 0 0-4.5 0Zm12 0a2.25 2.25 0 1 0 4.5 0 2.25 2.25 0 0 0-4.5 0Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class SiteDecorationPageController {

    private final SiteDecorationAdminService decorations;
    private final VisitorSamples samples;

    public SiteDecorationPageController(SiteDecorationAdminService decorations, VisitorSamples samples) {
        this.decorations = decorations;
        this.samples = samples;
    }

    @GetMapping(value = "/admin/site-decorations", produces = MediaType.TEXT_HTML_VALUE)
    public String list(Model model) {
        model.addAttribute("decorations", decorations.findAll());
        model.addAttribute("maxImageBytes", SiteDecorationAdminService.MAX_BYTES);
        model.addAttribute("maxPlace", SiteDecorationRequest.MAX_PLACE);
        model.addAttribute("samples", samples.find());
        return "admin/site-decorations";
    }
}
