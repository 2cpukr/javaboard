package com.javaboard.service.collection;

import com.javaboard.domain.collection.CollectionKey;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.dto.collection.CollectionLook;
import com.javaboard.dto.collection.CollectionPicture;
import com.javaboard.repository.collection.PostCollectionImageRepository;
import com.javaboard.repository.collection.PostCollectionOldAddressRepository;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.service.collection.theme.CollectionPalette;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.settings.SiteTheme;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/** Finds members' collections, and how each looks. */
@Service
public class CollectionDirectory {

    private final PostCollectionRepository collections;
    private final PostCollectionOldAddressRepository oldAddresses;
    private final PostCollectionImageRepository images;
    private final CollectionSwitch collectionSwitch;
    private final MemberRecords members;
    private final MemberDisplayNames names;
    private final SiteTheme siteTheme;

    public CollectionDirectory(PostCollectionRepository collections, PostCollectionOldAddressRepository oldAddresses,
                               PostCollectionImageRepository images, CollectionSwitch collectionSwitch, MemberRecords members, MemberDisplayNames names,
                               SiteTheme siteTheme) {
        this.collections = collections;
        this.oldAddresses = oldAddresses;
        this.images = images;
        this.collectionSwitch = collectionSwitch;
        this.members = members;
        this.names = names;
        this.siteTheme = siteTheme;
    }

    /** The member's own, open or not; empty before they first change something. */
    @Transactional(readOnly = true)
    public Optional<PostCollection> own(Long memberId) {
        return collections.findByMemberId(memberId);
    }

    /**
     * The collection at this address, for whoever opens it: 404 while collections are off, while its member keeps it
     * closed (they still see it themselves) and once its member is not an active one.
     *
     * @throws CollectionMovedException when it had this address before
     */
    @Transactional(readOnly = true)
    public PostCollection shown(String key, Long viewerId) {
        collectionSwitch.require();
        var written = Optional.ofNullable(key).filter(CollectionKey::wellFormed).orElseThrow(CollectionSwitch::missing);
        var found = collections.findByPublicKey(written);
        if (found.isEmpty()) {
            oldAddresses.findCollection(written).filter(collection -> visible(collection, viewerId)).ifPresent(collection -> {
                throw new CollectionMovedException(collection.getPublicKey());
            });
        }
        return found.filter(collection -> visible(collection, viewerId)).orElseThrow(CollectionSwitch::missing);
    }

    boolean visible(PostCollection collection, Long viewerId) {
        return collectionSwitch.enabled() && (collection.getMemberId().equals(viewerId)
                || collection.isOpen() && members.activeSessionAccount(collection.getMemberId()).isPresent());
    }

    @Transactional(readOnly = true)
    public CollectionLook look(PostCollection collection, Long viewerId) {
        var pictures = images.findByCollectionId(collection.getId());
        var author = MemberDisplayNames.Author.of(names.authors(List.of(collection.getMemberId())), collection.getMemberId());
        // Stored colours are checked again on the way out: they go into a stylesheet.
        var palette = CollectionPalette.of(collection.getThemeColors()).map(CollectionPalette::code).orElse(null);
        return new CollectionLook(collection.getPublicKey(), author.name() + "의 글 모음", collection.getStyle(),
                palette != null ? SiteTheme.DEFAULT : theme(collection), palette,
                picture(pictures, PostCollectionImage.Kind.LOGO), picture(pictures, PostCollectionImage.Kind.BANNER),
                collection.getMemberId().equals(viewerId), collection.isOpen(), author.key());
    }

    /** The chosen site theme, or the site's own when none was chosen or it is no longer offered. */
    private String theme(PostCollection collection) {
        return Optional.ofNullable(collection.getTheme()).filter(siteTheme.ids()::contains).orElseGet(siteTheme::current);
    }

    private static CollectionPicture picture(List<PostCollectionImage> pictures, PostCollectionImage.Kind kind) {
        return pictures.stream().filter(image -> image.getKind() == kind).findFirst()
                .map(image -> new CollectionPicture(image.getId(), CollectionImages.url(image.getId()), image.shownWidth(),
                        image.shownHeight())).orElse(null);
    }
}
