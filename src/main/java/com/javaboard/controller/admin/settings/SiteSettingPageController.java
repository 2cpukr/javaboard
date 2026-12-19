package com.javaboard.controller.admin.settings;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingLayoutService;
import com.javaboard.service.settings.siteicon.SiteIcon;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = "settings", label = "사이트 설정", group = "사이트", order = 10,
        icon = "M10.5 6h9.75M10.5 6a1.5 1.5 0 1 1-3 0m3 0a1.5 1.5 0 1 0-3 0M3.75 6H7.5m3 12h9.75m-9.75 0a1.5 1.5 0 0 1-3 0m3 0a1.5 1.5 0 0 0-3 0m-3.75 0H7.5m9-6h3.75m-3.75 0a1.5 1.5 0 0 1-3 0m3 0a1.5 1.5 0 0 0-3 0m-9.75 0h9.75")
@AdminPage
public class SiteSettingPageController {

    private final SiteSettingLayoutService layout;
    private final SiteIcon siteIcon;

    public SiteSettingPageController(SiteSettingLayoutService layout, SiteIcon siteIcon) {
        this.layout = layout;
        this.siteIcon = siteIcon;
    }

    @GetMapping(value = "/admin/settings", produces = MediaType.TEXT_HTML_VALUE)
    public String settingsPage(Model model) {
        model.addAttribute("settingsPage", layout.page());
        model.addAttribute("siteIconUrl", siteIcon.url());
        // The site icon box shows with this group's tab.
        model.addAttribute("siteIconGroup", SettingGroups.SITE);
        return "admin/site-settings";
    }
}
