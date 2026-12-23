package com.javaboard.controller.collection;

import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.dto.collection.CollectionAddressBox;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.service.collection.CollectionAddresses;
import com.javaboard.service.collection.CollectionButton;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionItems;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.mail.SiteAddress;
import com.javaboard.service.settings.SiteTheme;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.List;

/** What the member's "내 글 모음" page shows, before and after they have a collection. */
@Component
class MyCollectionPage {

    private final CollectionSwitch collectionSwitch;
    private final CollectionDirectory collections;
    private final CollectionItems items;
    private final CollectionFooters footers;
    private final CollectionButton button;
    private final SiteTheme siteTheme;
    private final SiteAddress address;
    private final CollectionAddresses addresses;

    MyCollectionPage(CollectionSwitch collectionSwitch, CollectionDirectory collections, CollectionItems items,
                     CollectionFooters footers, CollectionButton button, SiteTheme siteTheme, SiteAddress address,
                     CollectionAddresses addresses) {
        this.collectionSwitch = collectionSwitch;
        this.collections = collections;
        this.items = items;
        this.footers = footers;
        this.button = button;
        this.siteTheme = siteTheme;
        this.address = address;
        this.addresses = addresses;
    }

    /** The page; {@code refused}: the footer {@code sent} was refused and stays as typed. */
    String show(Long memberId, CollectionFooterForm sent, boolean refused, Model model) {
        collectionSwitch.require();
        PostCollection collection = collections.own(memberId).orElse(null);
        if (collection != null) {
            var look = collections.look(collection, memberId);
            model.addAttribute("look", look);
            model.addAttribute("collectionUrl", address.current() + look.path());
            model.addAttribute("chosenTheme", collection.getTheme() == null ? "" : collection.getTheme());
        }
        var base = address.current() + "/collections/";
        model.addAttribute("address", collection == null
                ? new CollectionAddressBox(base, "", PostCollection.AddressChange.FREE, List.of())
                : new CollectionAddressBox(base, collection.isAddressChosen() ? collection.getPublicKey() : "",
                        collection.addressChange(), addresses.old(collection)));
        model.addAttribute("rows", collection == null ? List.of() : items.rows(collection));
        model.addAttribute("anyBoard", button.anyBoard());
        model.addAttribute("styles", CollectionStyle.values());
        model.addAttribute("themes", siteTheme.choices());
        model.addAttribute("siteThemeId", siteTheme.current());
        var form = refused ? sent : footers.form(collection);
        model.addAttribute("footerForm", form);
        model.addAttribute("footerMax", CollectionFooterForm.MAX);
        model.addAttribute("editor", footers.editor(form));
        return "my/collection";
    }
}
