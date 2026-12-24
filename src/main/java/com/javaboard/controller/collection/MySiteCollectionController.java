package com.javaboard.controller.collection;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.collection.SiteCollectionSearch;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionTakedowns;
import com.javaboard.service.collection.site.SiteCollections;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 마이페이지 "사이트 모음": a member changes the site collection they manage, signed in to the site as always. Nothing here names the
 * admin area; for a member who manages none there is nothing here (404).
 */
@SitePage
@RequestMapping(MySiteCollectionController.PATH)
public class MySiteCollectionController extends SiteCollectionDeskController {

    static final String PATH = "/my/site-collections";
    private static final SiteCollectionDeskPlace PLACE = new SiteCollectionDeskPlace(PATH, "my/site-collection", true);

    private final SiteCollectionDeskPage page;
    private final SiteCollectionDesk desk;

    public MySiteCollectionController(SiteCollectionDeskParts parts) {
        super(parts, PLACE);
        this.page = parts.page();
        this.desk = parts.desk();
    }

    @GetMapping
    public String mine() {
        return "redirect:" + PLACE.base(own());
    }

    /** Where a notification of an author's request leads ({@link SiteCollectionTakedowns#REQUESTS}). */
    @GetMapping("/requests")
    public String newRequests() {
        return "redirect:" + PLACE.base(own()) + "/requests";
    }

    private Long own() {
        return desk.mine().orElseThrow(SiteCollections::missing).getId();
    }

    @GetMapping("/{id:\\d+}/find")
    public String find(@PathVariable Long id, @ModelAttribute SiteCollectionSearch search,
                       @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        return this.page.find(PLACE, id, search, page, authentication, model);
    }
}
