package com.javaboard.controller.admin.collection;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollectionAdmin;
import com.javaboard.service.settings.SettingLinks;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** "사이트 모음": every collection of the site with who looks after it ({@link com.javaboard.service.collection.site.SiteCollectionStaff}). */
@AdminPage
@AdminMenu(value = SiteCollectionAdmin.MENU, label = "사이트 모음", group = "게시판", order = 48,
        icon = "M6 6.878V6a2.25 2.25 0 0 1 2.25-2.25h7.5A2.25 2.25 0 0 1 18 6v.878m-12 0c.235-.083.487-.128.75-.128h10.5c.263 0 .515.045.75.128m-12 0A2.25 2.25 0 0 0 4.5 9v.878m13.5-3A2.25 2.25 0 0 1 19.5 9v.878m0 0a2.246 2.246 0 0 0-.75-.128H5.25c-.263 0-.515.045-.75.128m15 0A2.25 2.25 0 0 1 21 12v6a2.25 2.25 0 0 1-2.25 2.25H5.25A2.25 2.25 0 0 1 3 18v-6c0-.98.626-1.813 1.5-2.122")
public class SiteCollectionAdminController {

    private final SiteCollectionAdmin admin;
    private final SiteCollectionSwitch siteSwitch;
    private final SettingLinks settingLinks;

    public SiteCollectionAdminController(SiteCollectionAdmin admin, SiteCollectionSwitch siteSwitch, SettingLinks settingLinks) {
        this.admin = admin;
        this.siteSwitch = siteSwitch;
        this.settingLinks = settingLinks;
    }

    @GetMapping(value = "/admin/" + SiteCollectionAdmin.MENU, produces = MediaType.TEXT_HTML_VALUE)
    public String collections(Model model) {
        model.addAttribute("rows", admin.rows());
        model.addAttribute("siteOff", !siteSwitch.enabled());
        model.addAttribute("settingTab", settingLinks.tab(SiteCollectionSwitch.KEY));
        return "admin/site-collections";
    }
}
