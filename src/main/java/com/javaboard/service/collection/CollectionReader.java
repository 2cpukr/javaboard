package com.javaboard.service.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.dto.collection.CollectionTile;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.PostTeasers;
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
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What one viewer sees of a collection, by the boards' own rules at that moment (user decisions 2027-01-02). Only posts that
 * every member may read are shown, and of one kept back nothing is told, not even that it is there. A visitor sees the title
 * alone, without text, picture and date, of a post for members and of one that takes points: opening it asks to sign in.
 * A member sees the start of all of them. That is decided on every request; only the posts' openings and pictures are
 * kept ({@link CollectionTeasers}).
 */
@Service
public class CollectionReader {

    /** Where a post stands: as the viewer sees it listed, how many posts they see, and the next one. */
    public record Place(CollectionTile tile, int count, CollectionTile next) {
    }

    /** {@code signIn}: a visitor sees its title alone. */
    private record Seen(Chosen chosen, boolean signIn) {
    }

    private final CollectionPosts posts;
    private final BoardAccess access;
    private final ArticleReading reading;
    private final CollectionTeasers teasers;
    private final BoardSkins skins;
    private final DisplayTime displayTime;

    public CollectionReader(CollectionPosts posts, BoardAccess access, ArticleReading reading,
                            CollectionTeasers teasers, BoardSkins skins, DisplayTime displayTime) {
        this.posts = posts;
        this.access = access;
        this.reading = reading;
        this.teasers = teasers;
        this.skins = skins;
        this.displayTime = displayTime;
    }

    /** The posts as the viewer sees them; {@code viewerId} is {@code null} for a visitor. */
    @Transactional(readOnly = true)
    public List<CollectionTile> tiles(PostCollection collection, Authentication authentication, Long viewerId) {
        var seen = seen(collection, authentication, viewerId);
        var shown = new HashMap<Long, PostTeasers.Teaser>();
        seen.stream().filter(post -> !post.signIn()).map(Seen::chosen).collect(Collectors.groupingBy(Chosen::board))
                .forEach((board, chosen) -> {
                    var permissions = access.permissions(authentication, board);
                    shown.putAll(teasers.of(board, chosen.stream().map(Chosen::post)
                            .filter(post -> reading.showsOpening(post, viewerId, permissions)).toList()));
                });
        Map<Long, CollectionScope> scopes = collection.isOf(viewerId)
                ? posts.scopes(seen.stream().map(Seen::chosen).toList()) : Map.of();
        return seen.stream().map(entry -> {
            var post = entry.chosen().post();
            var board = entry.chosen().board();
            var path = path(collection, entry.chosen());
            if (entry.signIn()) {
                return CollectionTile.signIn(post.getId(), path, post.getTitle(), board.getName(), board.getCode(), post.getAuthorId());
            }
            var teaser = shown.get(post.getId());
            return new CollectionTile(post.getId(), path, post.getTitle(), board.getName(), board.getCode(),
                    displayTime.formatDate(post.getCreatedAt()), teaser == null ? null : teaser.opening(),
                    teaser == null ? null : teaser.imageUrl(), scopes.get(post.getId()), post.getAuthorId());
        }).toList();
    }

    /** The post after this one among those the viewer sees; {@code null} after the last. 404 when it is not among them. */
    @Transactional(readOnly = true)
    public Place place(PostCollection collection, Long articleId, Authentication authentication, Long viewerId) {
        var tiles = tiles(collection, authentication, viewerId);
        for (int at = 0; at < tiles.size(); at++) {
            if (tiles.get(at).articleId().equals(articleId)) {
                return new Place(tiles.get(at), tiles.size(), at + 1 < tiles.size() ? tiles.get(at + 1) : null);
            }
        }
        throw new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다.");
    }

    /** A post's page in the member's collection; one of a board without post pages (한줄) or of the site's opens on its board. */
    private String path(PostCollection collection, Chosen chosen) {
        return !collection.isOfSite() && skins.of(chosen.board().getSkin()).postPages()
                ? "/moum/" + collection.getPublicKey() + "/" + chosen.post().getId()
                : PostLinks.post(chosen.board().getCode(), chosen.post().getId());
    }

    private List<Seen> seen(PostCollection collection, Authentication authentication, Long viewerId) {
        boolean visitor = viewerId == null;
        boolean own = collection.isOf(viewerId);
        Set<Long> paid = visitor ? reading.closedToVisitors() : Set.of();
        var all = posts.of(collection).stream().filter(Chosen::allowed).toList();
        var scopes = posts.scopes(all);
        var seen = new ArrayList<Seen>();
        for (var chosen : all) {
            var board = chosen.board();
            // Its own member still sees it, marked with who can read it.
            if (!own && !scopes.get(chosen.post().getId()).everyMember()) {
                continue;
            }
            boolean reads = access.permissions(authentication, board).read();
            // A member this board keeps out all the same (a rule of their own) is told nothing.
            if (reads || visitor) {
                seen.add(new Seen(chosen, !reads || paid.contains(board.getId())));
            }
        }
        return seen;
    }
}
