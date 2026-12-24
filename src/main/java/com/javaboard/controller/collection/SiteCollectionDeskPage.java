package com.javaboard.controller.collection;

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

/** What the tabs of a site collection's screen show: its posts, finding more, its dress and the authors' requests. */
@Component
public class SiteCollectionDeskPage {

    enum Tab { POSTS, FIND, LOOK, REQUESTS }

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

    /** The posts in it, with the search beside them unless that has a tab of its own. */
    String posts(SiteCollectionDeskPlace place, Long id, SiteCollectionSearch search, int page, Authentication authentication,
                 Model model) {
        var site = frame(place, id, Tab.POSTS, model);
        model.addAttribute("rows", picks.rows(site));
        if (!place.findsApart()) {
            addFound(place, site, search, page, authentication, model);
        }
        return place.view();
    }

    String find(SiteCollectionDeskPlace place, Long id, SiteCollectionSearch search, int page, Authentication authentication,
                Model model) {
        addFound(place, frame(place, id, Tab.FIND, model), search, page, authentication, model);
        return place.view();
    }

    private void addFound(SiteCollectionDeskPlace place, SiteCollection site, SiteCollectionSearch search, int page,
                          Authentication authentication, Model model) {
        model.addAttribute("search", search);
        model.addAttribute("boards", finder.boards(authentication));
        model.addAttribute("orders", SiteCollectionSearch.Order.values());
        model.addAttribute("periods", SiteCollectionSearch.Period.values());
        model.addAttribute("listUrl", search.at(place.find(site.getId())));
        AdminListPage.show(model, "found", page, number -> finder.find(site, search, number, authentication));
    }

    /** {@code refused}: a form sent and refused stays as typed; {@code null} for what is saved. */
    String look(SiteCollectionDeskPlace place, Long id, SiteCollectionNameForm refusedName, CollectionFooterForm refusedFooter,
                Model model) {
        var site = frame(place, id, Tab.LOOK, model);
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
        model.addAttribute("editor", footers.editor(footer, place.base(id) + "/footer/images"));
        return place.view();
    }

    /** The requests; looking at them marks the new ones seen when it is the manager who looks. */
    String requests(SiteCollectionDeskPlace place, Long id, Model model) {
        var site = frame(place, id, Tab.REQUESTS, model);
        model.addAttribute("requestTotal", takedowns.count(site));
        model.addAttribute("requests", takedowns.rows(site));
        if (desk.managing()) {
            takedowns.see(site);
        }
        return place.view();
    }

    private SiteCollection frame(SiteCollectionDeskPlace place, Long id, Tab tab, Model model) {
        var site = desk.require(id);
        var look = directory.siteLook(site, true);
        model.addAttribute("tab", tab.name());
        model.addAttribute("base", place.base(id));
        model.addAttribute("site", site);
        model.addAttribute("look", look);
        model.addAttribute("siteOff", !siteSwitch.enabled());
        model.addAttribute("firstPage", firstPage.isPicked(site));
        model.addAttribute("firstPageForEveryone", firstPage.forEveryone());
        model.addAttribute("collectionUrl", address.current() + look.path());
        model.addAttribute("postCount", picks.count(site));
        model.addAttribute("freshRequests", takedowns.fresh(site));
        return site;
    }
}
