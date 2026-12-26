package com.javaboard.controller.collection;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.dto.collection.CollectionAddressBox;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.dto.collection.CollectionPostSearch;
import com.javaboard.service.collection.CollectionAddresses;
import com.javaboard.service.collection.CollectionButton;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionFinder;
import com.javaboard.service.collection.CollectionItems;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.mail.SiteAddress;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.List;

/** What the tabs of the member's "내 글 모음" show, before and after they have a collection. */
@Component
class MyCollectionPage {

    static final String PATH = "/my/collection";
    private static final String VIEW = "my/collection";

    enum Tab { POSTS, ADD, LOOK, VISITS }

    private final CollectionSwitch collectionSwitch;
    private final CollectionDirectory collections;
    private final CollectionItems items;
    private final CollectionFinder finder;
    private final CollectionButton button;
    private final CollectionLookBox lookBox;
    private final SiteAddress address;
    private final CollectionAddresses addresses;

    MyCollectionPage(CollectionSwitch collectionSwitch, CollectionDirectory collections, CollectionItems items,
                     CollectionFinder finder, CollectionButton button, CollectionLookBox lookBox, SiteAddress address,
                     CollectionAddresses addresses) {
        this.collectionSwitch = collectionSwitch;
        this.collections = collections;
        this.items = items;
        this.finder = finder;
        this.button = button;
        this.lookBox = lookBox;
        this.address = address;
        this.addresses = addresses;
    }

    String posts(Long memberId, Model model) {
        var collection = frame(memberId, Tab.POSTS, model);
        model.addAttribute("rows", collection == null ? List.of() : items.rows(collection));
        model.addAttribute("anyBoard", button.anyBoard());
        return VIEW;
    }

    String find(Long memberId, CollectionPostSearch search, int page, Authentication member, Model model) {
        var collection = frame(memberId, Tab.ADD, model);
        model.addAttribute("search", search);
        model.addAttribute("anyBoard", button.anyBoard());
        AdminListPage.show(model, "found", page, number -> finder.find(memberId, collection, search, number, member));
        return VIEW;
    }

    /** {@code refused}: a footer sent and refused stays as typed; {@code null} for what is saved. */
    String look(Long memberId, CollectionFooterForm refused, Authentication member, Model model) {
        var collection = frame(memberId, Tab.LOOK, model);
        lookBox.ofMember(collection, refused, member, model);
        return VIEW;
    }

    /** The box and the tabs above every tab; the member's collection, {@code null} before they have one. */
    PostCollection frame(Long memberId, Tab tab, Model model) {
        collectionSwitch.require();
        PostCollection collection = collections.own(memberId).orElse(null);
        if (collection != null) {
            var look = collections.look(collection, memberId);
            model.addAttribute("look", look);
            model.addAttribute("collectionUrl", address.current() + look.path());
        }
        var base = address.current() + "/moum/";
        model.addAttribute("tab", tab.name());
        model.addAttribute("postCount", collection == null ? 0 : items.count(collection));
        model.addAttribute("address", collection == null
                ? new CollectionAddressBox(base, "", PostCollection.AddressChange.FREE, List.of())
                : new CollectionAddressBox(base, collection.isAddressChosen() ? collection.getPublicKey() : "",
                        collection.addressChange(), addresses.old(collection)));
        return collection;
    }
}
