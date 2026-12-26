package com.javaboard.service.collection.site;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.CollectionTile;
import com.javaboard.dto.collection.SiteCollectionByline;
import com.javaboard.dto.collection.SiteCollectionPageView;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionReader;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.message.BlockedMembers;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What one viewer sees of a site collection: the posts the boards let them read ({@link CollectionReader}), whose each is,
 * and no post of a member they blocked.
 */
@Service
public class SiteCollectionReader {

    private final CollectionReader reader;
    private final SiteCollections collections;
    private final CollectionDirectory directory;
    private final PostCollectionRepository memberCollections;
    private final CollectionSwitch memberSwitch;
    private final MemberDisplayNames names;
    private final BlockedMembers blockedMembers;

    public SiteCollectionReader(CollectionReader reader, SiteCollections collections, CollectionDirectory directory,
                                PostCollectionRepository memberCollections, CollectionSwitch memberSwitch, MemberDisplayNames names, BlockedMembers blockedMembers) {
        this.reader = reader;
        this.collections = collections;
        this.directory = directory;
        this.memberCollections = memberCollections;
        this.memberSwitch = memberSwitch;
        this.names = names;
        this.blockedMembers = blockedMembers;
    }

    @Transactional(readOnly = true)
    public SiteCollectionPageView page(SiteCollection site, Authentication authentication, Long viewerId) {
        var listing = reader.listing(site.getCollection(), authentication, viewerId);
        var ids = listing.tiles().stream().map(CollectionTile::authorId).filter(Objects::nonNull).collect(Collectors.toSet());
        var authors = names.authors(ids);
        var blocked = blockedMembers.keysOf(viewerId);
        var tiles = listing.tiles().stream().filter(tile -> !BlockedMembers.hides(blocked,
                MemberDisplayNames.Author.of(authors, tile.authorId()).key())).toList();
        var own = openCollections(ids);
        var bylines = new HashMap<Long, SiteCollectionByline>();
        tiles.forEach(tile -> bylines.put(tile.articleId(), new SiteCollectionByline(
                MemberDisplayNames.Author.of(authors, tile.authorId()).name(), own.get(tile.authorId()))));
        return new SiteCollectionPageView(directory.siteLook(site, collections.changes(site, authentication, viewerId)),
                site.getIntro(), names.known(site.getManagerId()), tiles, bylines, listing.hidden());
    }

    /** The addresses of these members' own open collections, by member. */
    private Map<Long, String> openCollections(Set<Long> memberIds) {
        var paths = new HashMap<Long, String>();
        if (memberSwitch.enabled() && !memberIds.isEmpty()) {
            for (var row : memberCollections.findOpenKeys(memberIds)) {
                paths.put((Long) row[0], "/collections/" + row[1]);
            }
        }
        return paths;
    }
}
