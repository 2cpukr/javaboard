package com.javaboard.controller.collection;

import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.controller.board.BoardPages;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.theme.CollectionPalette;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionReader;
import com.javaboard.service.collection.site.SiteCollections;
import com.javaboard.service.mail.SiteAddress;
import com.javaboard.service.settings.SiteTheme;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * The site's 모음 as anyone opens it ({@code /moum/}): members' posts its managers picked, in its own look like a member's
 * collection, with no site header or sidebar (user decision 2027-01-02). Nothing on the site leads here: whoever has the
 * address opens it.
 */
@SitePage
@AnalyticsPage
public class SiteCollectionPageController implements SitePublicPages {

    private static final String BARE = "/moum";

    private final SiteCollections collections;
    private final SiteCollectionReader reader;
    private final SiteCollectionDesk desk;
    private final CollectionFooters footers;
    private final SiteAddress address;

    public SiteCollectionPageController(SiteCollections collections, SiteCollectionReader reader, SiteCollectionDesk desk,
                                        CollectionFooters footers, SiteAddress address) {
        this.collections = collections;
        this.reader = reader;
        this.desk = desk;
        this.footers = footers;
        this.address = address;
    }

    @Override
    public List<String> paths() {
        return List.of(BARE, SiteCollection.PATH);
    }

    @GetMapping(BARE)
    public String bare() {
        return "redirect:" + SiteCollection.PATH;
    }

    /** Who changes it may look at it in an imported theme's colours before saving them ({@code palette}). */
    @GetMapping(SiteCollection.PATH)
    public String collection(@RequestParam(required = false) String palette,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var viewerId = BoardPages.userId(principal);
        var site = collections.shown(authentication, viewerId);
        var page = reader.page(site, authentication, viewerId);
        var preview = page.look().owner() ? CollectionPalette.of(palette).map(CollectionPalette::readable).orElse(null) : null;
        model.addAttribute("page", page);
        model.addAttribute("look", preview == null ? page.look() : page.look().withPalette(SiteTheme.DEFAULT, preview.code()));
        model.addAttribute("previewed", preview != null);
        // An administrator changes it in the admin area, which no page of the site names.
        model.addAttribute("manages", page.look().owner() && desk.managing());
        model.addAttribute("visitor", BoardPages.isVisitor(authentication));
        model.addAttribute("collectionFooter", footers.html(site.getCollection()));
        model.addAttribute("collectionUrl", address.current() + page.look().path());
        model.addAttribute("pictureUrl", address.current());
        return "collection/site";
    }
}
