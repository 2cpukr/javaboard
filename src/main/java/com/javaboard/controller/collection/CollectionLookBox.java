package com.javaboard.controller.collection;

import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionReader;
import com.javaboard.service.collection.site.SiteCollectionReader;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteTheme;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * What "꾸미기" shows (collection/dressing.html), of a member's collection and of the site's: the choices, the footer's editor
 * and the preview, which holds the first posts as others see them.
 */
@Component
class CollectionLookBox {

    private static final int PREVIEWED = 9;

    private final SiteTheme siteTheme;
    private final CollectionFooters footers;
    private final CollectionReader reader;
    private final SiteCollectionReader siteReader;

    CollectionLookBox(SiteTheme siteTheme, CollectionFooters footers, CollectionReader reader, SiteCollectionReader siteReader) {
        this.siteTheme = siteTheme;
        this.footers = footers;
        this.reader = reader;
        this.siteReader = siteReader;
    }

    /** {@code collection}: {@code null} before the member has one; {@code refused}: a footer that stays as typed. */
    void ofMember(PostCollection collection, CollectionFooterForm refused, Authentication viewer, Model model) {
        choices(collection, refused, CollectionFooters.UPLOADS, model);
        if (collection != null) {
            var tiles = reader.listing(collection, viewer, null).tiles();
            model.addAttribute("previewCount", tiles.size());
            model.addAttribute("previewTiles", tiles.stream().limit(PREVIEWED).toList());
        }
    }

    void ofSite(SiteCollection site, CollectionFooterForm refused, String uploads, Authentication viewer, Model model) {
        choices(site.getCollection(), refused, uploads, model);
        var page = siteReader.page(site, viewer, null);
        model.addAttribute("previewCount", page.tiles().size());
        model.addAttribute("previewTiles", page.tiles().stream().limit(PREVIEWED).toList());
        model.addAttribute("previewBylines", page.bylines());
    }

    private void choices(PostCollection collection, CollectionFooterForm refused, String uploads, Model model) {
        var theme = collection == null || collection.getTheme() == null ? "" : collection.getTheme();
        model.addAttribute("chosenTheme", theme);
        model.addAttribute("styles", CollectionStyle.values());
        model.addAttribute("themes", siteTheme.choices());
        model.addAttribute("siteThemeId", siteTheme.current());
        model.addAttribute("themeName", collection != null && collection.getThemeColors() != null ? "가져온 테마"
                : siteTheme.choices().stream().filter(choice -> choice.value().equals(theme)).findFirst()
                .map(SiteSettingDefinition.Choice::label).orElse("사이트 테마 따라가기"));
        var saved = footers.form(collection);
        var form = refused != null ? refused : saved;
        model.addAttribute("footerSaved", saved.getContentDoc() == null ? null : saved.getContent());
        model.addAttribute("footerForm", form);
        model.addAttribute("footerMax", CollectionFooterForm.MAX);
        model.addAttribute("editor", footers.editor(form, uploads));
    }
}
