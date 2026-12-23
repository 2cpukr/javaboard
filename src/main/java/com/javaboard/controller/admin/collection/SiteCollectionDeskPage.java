package com.javaboard.controller.admin.collection;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.dto.collection.SiteCollectionNameForm;
import com.javaboard.dto.collection.SiteCollectionSearch;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionFinder;
import com.javaboard.service.collection.site.SiteCollectionFirstPage;
import com.javaboard.service.collection.site.SiteCollectionPicks;
import com.javaboard.service.collection.site.SiteCollectionTakedowns;
import com.javaboard.service.mail.SiteAddress;
import com.javaboard.service.settings.SiteTheme;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** What the three tabs of a site collection's screen show: picking posts, dressing it and the authors' requests. */
@Component
class SiteCollectionDeskPage {

    enum Tab { POSTS, LOOK, REQUESTS }

    private final SiteCollectionDesk desk;
    private final SiteCollectionPicks picks;
    private final SiteCollectionFinder finder;
    private final SiteCollectionTakedowns takedowns;
    private final SiteCollectionFirstPage firstPage;
    private final SiteCollectionSwitch siteSwitch;
    private final CollectionDirectory directory;
    private final CollectionFooters footers;
    private final SiteTheme siteTheme;
    private final SiteAddress address;

    SiteCollectionDeskPage(SiteCollectionDesk desk, SiteCollectionPicks picks, SiteCollectionFinder finder,
                           SiteCollectionTakedowns takedowns, SiteCollectionFirstPage firstPage, SiteCollectionSwitch siteSwitch,
                           CollectionDirectory directory, CollectionFooters footers, SiteTheme siteTheme, SiteAddress address) {
        this.desk = desk;
        this.picks = picks;
        this.finder = finder;
        this.takedowns = takedowns;
        this.firstPage = firstPage;
        this.siteSwitch = siteSwitch;
        this.directory = directory;
        this.footers = footers;
        this.siteTheme = siteTheme;
        this.address = address;
    }

    static String base(Long id) {
        return "/admin/" + SiteCollectionDesk.MENU + "/" + id;
    }

    String posts(Long id, SiteCollectionSearch search, int page, Authentication authentication, Model model) {
        var site = frame(id, Tab.POSTS, model);
        model.addAttribute("rows", picks.rows(site));
        model.addAttribute("search", search);
        model.addAttribute("boards", finder.boards(authentication));
        model.addAttribute("orders", SiteCollectionSearch.Order.values());
        model.addAttribute("periods", SiteCollectionSearch.Period.values());
        model.addAttribute("listUrl", search.at(base(id)));
        AdminListPage.show(model, "found", page, number -> finder.find(site, search, number, authentication));
        return "admin/my-collection";
    }

    /** {@code refused}: a form sent and refused stays as typed; {@code null} for what is saved. */
    String look(Long id, SiteCollectionNameForm refusedName, CollectionFooterForm refusedFooter, Model model) {
        var site = frame(id, Tab.LOOK, model);
        var collection = site.getCollection();
        model.addAttribute("nameForm", refusedName != null ? refusedName
                : new SiteCollectionNameForm(site.getTitle(), site.getIntro()));
        model.addAttribute("titleMax", SiteCollection.TITLE_LENGTH);
        model.addAttribute("introMax", SiteCollection.INTRO_LENGTH);
        model.addAttribute("chosenTheme", collection.getTheme() == null ? "" : collection.getTheme());
        model.addAttribute("styles", CollectionStyle.values());
        model.addAttribute("themes", siteTheme.choices());
        model.addAttribute("siteThemeId", siteTheme.current());
        var footer = refusedFooter != null ? refusedFooter : footers.form(collection);
        model.addAttribute("footerForm", footer);
        model.addAttribute("footerMax", CollectionFooterForm.MAX);
        model.addAttribute("editor", footers.editor(footer, base(id) + "/footer/images"));
        return "admin/my-collection";
    }

    /** The requests; looking at them marks the new ones seen when it is the manager who looks. */
    String requests(Long id, Model model) {
        var site = frame(id, Tab.REQUESTS, model);
        model.addAttribute("requestTotal", takedowns.count(site));
        model.addAttribute("requests", takedowns.rows(site));
        if (desk.mine().filter(own -> own.getId().equals(id)).isPresent()) {
            takedowns.see(site);
        }
        return "admin/my-collection";
    }

    private SiteCollection frame(Long id, Tab tab, Model model) {
        var site = desk.require(id);
        var look = directory.siteLook(site, true);
        model.addAttribute("tab", tab.name());
        model.addAttribute("base", base(id));
        model.addAttribute("site", site);
        model.addAttribute("look", look);
        model.addAttribute("mine", desk.mine().filter(own -> own.getId().equals(id)).isPresent());
        model.addAttribute("siteOff", !siteSwitch.enabled());
        model.addAttribute("firstPage", firstPage.isPicked(site));
        model.addAttribute("firstPageForEveryone", firstPage.forEveryone());
        model.addAttribute("collectionUrl", address.current() + look.path());
        model.addAttribute("freshRequests", takedowns.fresh(site));
        return site;
    }
}
