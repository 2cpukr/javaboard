package com.javaboard.controller.admin.collection;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionManagers;
import com.javaboard.service.collection.site.SiteCollectionPicks;
import com.javaboard.service.collection.site.SiteCollectionStaff;
import com.javaboard.service.collection.site.SiteCollections;
import com.javaboard.service.settings.SettingLinks;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * "모음": whether the site's 모음 ({@code /moum/}) is open, and the members who look after it together
 * ({@link SiteCollectionManagers}). Changing what is in it is on its own screen ({@link SiteCollectionDeskAdminController}).
 */
@AdminPage
@AdminMenu(value = SiteCollectionStaff.MENU, label = "모음", group = "게시판", order = 48,
        icon = "M6 6.878V6a2.25 2.25 0 0 1 2.25-2.25h7.5A2.25 2.25 0 0 1 18 6v.878m-12 0c.235-.083.487-.128.75-.128h10.5c.263 0 .515.045.75.128m-12 0A2.25 2.25 0 0 0 4.5 9v.878m13.5-3A2.25 2.25 0 0 1 19.5 9v.878m0 0a2.246 2.246 0 0 0-.75-.128H5.25c-.263 0-.515.045-.75.128m15 0A2.25 2.25 0 0 1 21 12v6a2.25 2.25 0 0 1-2.25 2.25H5.25A2.25 2.25 0 0 1 3 18v-6c0-.98.626-1.813 1.5-2.122")
public class SiteCollectionAdminController {

    static final String PATH = "/admin/" + SiteCollectionStaff.MENU;

    private final SiteCollectionManagers managers;
    private final SiteCollectionDesk desk;
    private final SiteCollections collections;
    private final SiteCollectionPicks picks;
    private final SiteCollectionSwitch siteSwitch;
    private final SettingLinks settingLinks;

    public SiteCollectionAdminController(SiteCollectionManagers managers, SiteCollectionDesk desk, SiteCollections collections,
                                         SiteCollectionPicks picks, SiteCollectionSwitch siteSwitch, SettingLinks settingLinks) {
        this.managers = managers;
        this.desk = desk;
        this.collections = collections;
        this.picks = picks;
        this.siteSwitch = siteSwitch;
        this.settingLinks = settingLinks;
    }

    @GetMapping(value = PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String show(Model model) {
        var site = collections.get();
        model.addAttribute("managers", managers.rows());
        model.addAttribute("open", site.getCollection().isOpen());
        model.addAttribute("postCount", picks.count(site));
        model.addAttribute("sitePath", SiteCollection.PATH);
        model.addAttribute("siteOff", !siteSwitch.enabled());
        model.addAttribute("settingTab", settingLinks.tab(SiteCollectionSwitch.KEY));
        return "admin/site-collections";
    }

    @PostMapping(PATH + "/open")
    public String open(@RequestParam boolean open, RedirectAttributes flash) {
        desk.open(open);
        flash.addFlashAttribute("saved", open ? "모음을 열었습니다." : "모음을 닫았습니다.");
        return "redirect:" + PATH;
    }
}
