package com.javaboard.controller.collection;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.visits.CollectionVisitStats;
import com.javaboard.service.mail.SiteAddress;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URI;

/** "모음 방문 통계": the visits to the member's own collection, never another's; 404 before they have one. */
@SitePage
public class MyCollectionVisitsController {

    private final MyCollectionPage page;
    private final CollectionVisitStats stats;
    private final SiteAddress address;

    public MyCollectionVisitsController(MyCollectionPage page, CollectionVisitStats stats, SiteAddress address) {
        this.page = page;
        this.stats = stats;
        this.address = address;
    }

    @GetMapping("/my/collection/visits")
    public String visits(@RequestParam(defaultValue = "") String range,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        var collection = page.frame(principal.getUserId(), MyCollectionPage.Tab.VISITS, model);
        if (collection == null) {
            throw CollectionSwitch.missing();
        }
        model.addAttribute("visits", stats.of(collection, range));
        model.addAttribute("siteHost", URI.create(address.current()).getHost());
        return "my/collection-visits";
    }
}
