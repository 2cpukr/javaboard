package com.javaboard.controller.collection;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.dto.collection.SiteCollectionNameForm;
import com.javaboard.dto.collection.SiteCollectionSearch;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionFinder;
import com.javaboard.service.collection.site.SiteCollectionManagers;
import com.javaboard.service.collection.site.SiteCollectionPicks;
import com.javaboard.service.collection.site.SiteCollectionTakedowns;
import com.javaboard.service.mail.SiteAddress;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** What the tabs of the screen of the site's 모음 show: its posts, finding more, its dress and the authors' requests. */
@Component
public class SiteCollectionDeskPage {

    enum Tab { POSTS, FIND, LOOK, REQUESTS }

    private final SiteCollectionDesk desk;
    private final SiteCollectionPicks picks;
    private final SiteCollectionFinder finder;
    private final SiteCollectionTakedowns takedowns;
    private final SiteCollectionManagers managers;
    private final SiteCollectionSwitch siteSwitch;
    private final CollectionDirectory directory;
    private final CollectionLookBox lookBox;
    private final SiteAddress address;

    SiteCollectionDeskPage(SiteCollectionDesk desk, SiteCollectionPicks picks, SiteCollectionFinder finder,
                           SiteCollectionTakedowns takedowns, SiteCollectionManagers managers, SiteCollectionSwitch siteSwitch,
                           CollectionDirectory directory, CollectionLookBox lookBox, SiteAddress address) {
        this.desk = desk;
        this.picks = picks;
        this.finder = finder;
        this.takedowns = takedowns;
        this.managers = managers;
        this.siteSwitch = siteSwitch;
        this.directory = directory;
        this.lookBox = lookBox;
        this.address = address;
    }

    /** The posts in it, with the search beside them unless that has a tab of its own. */
    String posts(SiteCollectionDeskPlace place, SiteCollectionSearch search, int page, Authentication authentication,
                 Model model) {
        var site = frame(place, Tab.POSTS, model);
        model.addAttribute("rows", picks.rows(site));
        if (!place.findsApart()) {
            addFound(place, site, search, page, authentication, model);
        }
        return place.view();
    }

    String find(SiteCollectionDeskPlace place, SiteCollectionSearch search, int page, Authentication authentication,
                Model model) {
        addFound(place, frame(place, Tab.FIND, model), search, page, authentication, model);
        return place.view();
    }

    private void addFound(SiteCollectionDeskPlace place, SiteCollection site, SiteCollectionSearch search, int page,
                          Authentication authentication, Model model) {
        model.addAttribute("search", search);
        model.addAttribute("boards", finder.boards(authentication));
        model.addAttribute("orders", SiteCollectionSearch.Order.values());
        model.addAttribute("periods", SiteCollectionSearch.Period.values());
        model.addAttribute("listUrl", search.at(place.find()));
        AdminListPage.show(model, "found", page, number -> finder.find(site, search, number, authentication));
    }

    /** {@code refused}: a form sent and refused stays as typed; {@code null} for what is saved. */
    String look(SiteCollectionDeskPlace place, SiteCollectionNameForm refusedName, CollectionFooterForm refusedFooter,
                Authentication authentication, Model model) {
        var site = frame(place, Tab.LOOK, model);
        model.addAttribute("nameForm", refusedName != null ? refusedName : SiteCollectionDesk.nameForm(site));
        model.addAttribute("nameShown", SiteCollectionDesk.nameMark(site));
        model.addAttribute("titleMax", SiteCollection.TITLE_LENGTH);
        model.addAttribute("introMax", SiteCollection.INTRO_LENGTH);
        lookBox.ofSite(site, refusedFooter, place.path() + "/footer/images", authentication, model);
        return place.view();
    }

    /** The requests; looking at them marks the new ones seen when it is a manager who looks. */
    String requests(SiteCollectionDeskPlace place, Model model) {
        var site = frame(place, Tab.REQUESTS, model);
        model.addAttribute("requestTotal", takedowns.count());
        model.addAttribute("requests", takedowns.rows(site));
        if (desk.managing()) {
            takedowns.see();
        }
        return place.view();
    }

    private SiteCollection frame(SiteCollectionDeskPlace place, Tab tab, Model model) {
        var site = desk.require();
        var look = directory.siteLook(site, true);
        model.addAttribute("tab", tab.name());
        model.addAttribute("base", place.path());
        model.addAttribute("site", site);
        model.addAttribute("look", look);
        model.addAttribute("siteOff", !siteSwitch.enabled());
        model.addAttribute("collectionUrl", address.current() + look.path());
        model.addAttribute("postCount", picks.count(site));
        if (place.findsApart()) {
            model.addAttribute("managers", managers.nicknames());
        }
        model.addAttribute("freshRequests", takedowns.fresh());
        return site;
    }
}
