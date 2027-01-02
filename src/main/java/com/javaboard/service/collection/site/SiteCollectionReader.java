package com.javaboard.service.collection.site;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.CollectionTile;
import com.javaboard.dto.collection.SiteCollectionPageView;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionReader;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.message.BlockedMembers;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Objects;

/**
 * What one viewer sees of the site's 모음: the posts the boards let them read ({@link CollectionReader}), whose each is,
 * and no post of a member they blocked.
 */
@Service
public class SiteCollectionReader {

    private final CollectionReader reader;
    private final SiteCollections collections;
    private final CollectionDirectory directory;
    private final MemberDisplayNames names;
    private final BlockedMembers blockedMembers;

    public SiteCollectionReader(CollectionReader reader, SiteCollections collections, CollectionDirectory directory,
                                MemberDisplayNames names, BlockedMembers blockedMembers) {
        this.reader = reader;
        this.collections = collections;
        this.directory = directory;
        this.names = names;
        this.blockedMembers = blockedMembers;
    }

    @Transactional(readOnly = true)
    public SiteCollectionPageView page(SiteCollection site, Authentication authentication, Long viewerId) {
        var all = reader.tiles(site.getCollection(), authentication, viewerId);
        var authors = names.authors(all.stream().map(CollectionTile::authorId).filter(Objects::nonNull).toList());
        var blocked = blockedMembers.keysOf(viewerId);
        var tiles = all.stream().filter(tile -> !BlockedMembers.hides(blocked,
                MemberDisplayNames.Author.of(authors, tile.authorId()).key())).toList();
        var bylines = new HashMap<Long, MemberDisplayNames.Author>();
        tiles.forEach(tile -> bylines.put(tile.articleId(), MemberDisplayNames.Author.of(authors, tile.authorId())));
        return new SiteCollectionPageView(directory.siteLook(site, collections.changes(authentication, viewerId)),
                site.getIntro(), tiles, bylines);
    }
}
