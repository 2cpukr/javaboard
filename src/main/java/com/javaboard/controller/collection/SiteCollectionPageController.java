package com.javaboard.controller.collection;

import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.collection.CollectionLook;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollections;
import com.javaboard.service.collection.theme.CollectionPalette;
import com.javaboard.service.settings.SiteTheme;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** The site's collections (사이트 모음) as anyone opens them: one, and all of them. */
@SitePage
@AnalyticsPage
public class SiteCollectionPageController implements SitePublicPages {

    private final SiteCollections collections;
    private final SiteCollectionScreen screen;
    private final SiteCollectionSwitch siteSwitch;

    public SiteCollectionPageController(SiteCollections collections, SiteCollectionScreen screen, SiteCollectionSwitch siteSwitch) {
        this.collections = collections;
        this.screen = screen;
        this.siteSwitch = siteSwitch;
    }

    @Override
    public List<String> paths() {
        return List.of(SiteCollectionScreen.ALL, SiteCollectionScreen.ALL + "/*");
    }

    @GetMapping(SiteCollectionScreen.ALL)
    public String all(Authentication authentication, Model model) {
        if (!siteSwitch.enabled()) {
            throw SiteCollections.missing();
        }
        return screen.all(authentication, model);
    }

    /** The collection; who changes it may look at it in an imported theme's colours before saving them ({@code palette}). */
    @GetMapping(SiteCollectionScreen.ALL + "/{key}")
    public String collection(@PathVariable String key, @RequestParam(required = false) String palette,
                             Authentication authentication, Model model) {
        var site = collections.shown(key, authentication, SiteCollectionScreen.viewerId(authentication));
        var view = screen.show(site, authentication, model);
        if (model.getAttribute("look") instanceof CollectionLook look && look.owner()) {
            CollectionPalette.of(palette).map(CollectionPalette::readable).ifPresent(colors -> {
                model.addAttribute("look", look.withPalette(SiteTheme.DEFAULT, colors.code()));
                model.addAttribute("pageTheme", SiteTheme.DEFAULT);
                model.addAttribute("pagePalette", colors.code());
                model.addAttribute("previewed", true);
            });
        }
        return view;
    }
}
