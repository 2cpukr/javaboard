package com.javaboard.service.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.collection.CollectionListing;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.dto.collection.CollectionTile;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.PostTeasers;
import com.javaboard.service.board.SecretReaders;
import com.javaboard.service.board.VisitorCache;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.collection.CollectionPosts.Chosen;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What one viewer sees of a collection, by the boards' own rules at that moment: a post they may not read is not shown
 * at all, only counted (one made secret or closed to them not even that), and a post whose text they would not see for
 * free ({@link ArticleReading#showsText}) shows its title alone. Visitors all see the same, kept a few seconds
 * ({@link VisitorCache}).
 */
@Service
public class CollectionReader {

    /** Where a post stands: its board, how many posts the viewer sees, and the next one. */
    public record Place(String boardCode, int count, CollectionTile next) {
    }

    private record Seen(List<Chosen> posts, int hidden) {
    }

    private final CollectionPosts posts;
    private final BoardAccess access;
    private final SecretReaders secretReaders;
    private final ArticleReading reading;
    private final PostTeasers teasers;
    private final BoardSkins skins;
    private final DisplayTime displayTime;
    private final VisitorCache visitorCache;

    public CollectionReader(CollectionPosts posts, BoardAccess access, SecretReaders secretReaders, ArticleReading reading,
                            PostTeasers teasers, BoardSkins skins, DisplayTime displayTime, VisitorCache visitorCache) {
        this.posts = posts;
        this.access = access;
        this.secretReaders = secretReaders;
        this.reading = reading;
        this.teasers = teasers;
        this.skins = skins;
        this.displayTime = displayTime;
        this.visitorCache = visitorCache;
    }

    /** The posts as the viewer sees them; {@code viewerId} is {@code null} for a visitor. */
    @Transactional(readOnly = true)
    public CollectionListing listing(PostCollection collection, Authentication authentication, Long viewerId) {
        return viewerId == null ? visitorCache.get("collection", () -> read(collection, null, null), collection.getId())
                : read(collection, authentication, viewerId);
    }

    /** The post after this one among those the viewer sees; {@code null} after the last. 404 when it is not among them. */
    @Transactional(readOnly = true)
    public Place place(PostCollection collection, Long articleId, Authentication authentication, Long viewerId) {
        var tiles = listing(collection, authentication, viewerId).tiles();
        for (int at = 0; at < tiles.size(); at++) {
            if (tiles.get(at).articleId().equals(articleId)) {
                return new Place(tiles.get(at).boardCode(), tiles.size(), at + 1 < tiles.size() ? tiles.get(at + 1) : null);
            }
        }
        throw new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다.");
    }

    private CollectionListing read(PostCollection collection, Authentication authentication, Long viewerId) {
        var seen = seen(collection, authentication, viewerId);
        var shown = new HashMap<Long, PostTeasers.Teaser>();
        byBoard(seen.posts()).forEach((board, chosen) -> {
            var permissions = access.permissions(authentication, board);
            shown.putAll(teasers.of(board, chosen.stream()
                    .filter(post -> reading.showsText(board, post.post(), viewerId, permissions))
                    .map(post -> post.post().getId()).toList()));
        });
        Map<Long, CollectionScope> scopes = collection.getMemberId().equals(viewerId) ? posts.scopes(seen.posts()) : Map.of();
        return new CollectionListing(seen.posts().stream().map(chosen -> {
            var post = chosen.post();
            var teaser = shown.get(post.getId());
            return new CollectionTile(post.getId(), path(collection, chosen), post.getTitle(), chosen.board().getName(), chosen.board().getCode(),
                    displayTime.formatDate(post.getCreatedAt()), teaser == null ? null : teaser.opening(),
                    teaser == null ? null : teaser.imageUrl(),
                    scopes.get(post.getId()));
        }).toList(), seen.hidden());
    }

    /** A post's page in the collection; a post of a board without post pages (한줄) opens on its board. */
    private String path(PostCollection collection, Chosen chosen) {
        return skins.of(chosen.board().getSkin()).postPages()
                ? "/collections/" + collection.getPublicKey() + "/" + chosen.post().getId()
                : PostLinks.post(chosen.board().getCode(), chosen.post().getId());
    }

    private static Map<Board, List<Chosen>> byBoard(List<Chosen> posts) {
        return posts.stream().collect(Collectors.groupingBy(Chosen::board));
    }

    private Seen seen(PostCollection collection, Authentication authentication, Long viewerId) {
        var shown = new ArrayList<Chosen>();
        int hidden = 0;
        for (var chosen : posts.of(collection)) {
            if (!chosen.allowed()) {
                continue;
            }
            var permissions = access.permissions(authentication, chosen.board());
            if (permissions.read()) {
                if (secretReaders.sees(chosen.board(), chosen.post(), viewerId, permissions.moderate())) {
                    shown.add(chosen);
                }
            } else if (!chosen.post().isSecret() && chosen.board().getListScope() != ListScope.OWN) {
                hidden++;
            }
        }
        return new Seen(shown, hidden);
    }
}
