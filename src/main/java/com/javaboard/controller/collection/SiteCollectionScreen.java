package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.SiteCollectionPageView;
import com.javaboard.dto.collection.SiteCollectionTab;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.site.SiteCollectionFirstPage;
import com.javaboard.service.collection.site.SiteCollectionReader;
import com.javaboard.service.collection.site.SiteCollections;
import com.javaboard.service.mail.SiteAddress;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Shows a 사이트 모음 in the site's frame: at its own address, and as the site's first page when the settings choose it.
 */
@Component
public class SiteCollectionScreen {

    static final String LATEST = "/latest";
    static final String ALL = "/site-collections";

    private final SiteCollections collections;
    private final SiteCollectionReader reader;
    private final SiteCollectionFirstPage firstPage;
    private final CollectionFooters footers;
    private final SiteAddress address;

    public SiteCollectionScreen(SiteCollections collections, SiteCollectionReader reader, SiteCollectionFirstPage firstPage,
                                CollectionFooters footers, SiteAddress address) {
        this.collections = collections;
        this.reader = reader;
        this.firstPage = firstPage;
        this.footers = footers;
        this.address = address;
    }

    /** The collection the settings make this viewer's first page; empty for the newest posts, as when it has no post. */
    public Optional<String> firstPage(Authentication authentication, Model model) {
        var viewerId = viewerId(authentication);
        return firstPage.of(BoardPages.isVisitor(authentication)).flatMap(site -> {
            var page = reader.page(site, authentication, viewerId);
            if (page.empty()) {
                return Optional.empty();
            }
            model.addAttribute("firstPage", true);
            return Optional.of(show(site, page, authentication, model));
        });
    }

    String show(SiteCollection site, Authentication authentication, Model model) {
        return show(site, reader.page(site, authentication, viewerId(authentication)), authentication, model);
    }

    private String show(SiteCollection site, SiteCollectionPageView page, Authentication authentication, Model model) {
        var look = page.look();
        addTabs(look.path(), authentication, model);
        model.addAttribute("page", page);
        model.addAttribute("look", look);
        model.addAttribute("pageTheme", look.theme());
        model.addAttribute("pagePalette", look.palette());
        model.addAttribute("previewed", false);
        model.addAttribute("manages", managesOnTheSite(site, authentication));
        model.addAttribute("visitor", BoardPages.isVisitor(authentication));
        model.addAttribute("collectionFooter", footers.html(site.getCollection()));
        model.addAttribute("siteUrl", address.current());
        return "collection/site";
    }

    /** Every open collection, those without a post left out. */
    String all(Authentication authentication, Model model) {
        var viewerId = viewerId(authentication);
        addTabs(ALL, authentication, model);
        model.addAttribute("pages", collections.open().stream().map(site -> reader.page(site, authentication, viewerId))
                .filter(page -> !page.empty()).toList());
        model.addAttribute("siteUrl", address.current());
        return "collection/site-all";
    }

    /** The tabs with {@code current} marked; none while no collection is open. */
    public void addTabs(String current, Authentication authentication, Model model) {
        var open = collections.open();
        var tabs = new ArrayList<SiteCollectionTab>();
        if (!open.isEmpty()) {
            boolean elsewhere = firstPage.of(BoardPages.isVisitor(authentication)).isPresent();
            tabs.add(new SiteCollectionTab("최신 글", elsewhere ? LATEST : "/", LATEST.equals(current)));
            open.forEach(site -> tabs.add(new SiteCollectionTab(site.getTitle(), site.path(), site.path().equals(current))));
            tabs.add(new SiteCollectionTab("모음 모두 보기", ALL, ALL.equals(current)));
        }
        model.addAttribute("siteCollectionTabs", List.copyOf(tabs));
    }

    /** Its manager, signed in as the member they are: 마이페이지 opens for them. */
    private static boolean managesOnTheSite(SiteCollection site, Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() == null && site.isManagedBy(principal.getUserId());
    }

    static Long viewerId(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? BoardPages.userId(principal) : null;
    }
}
