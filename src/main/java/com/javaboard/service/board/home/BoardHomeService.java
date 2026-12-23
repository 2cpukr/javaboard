package com.javaboard.service.board.home;

import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.board.ArticleQueryService.RecentPost;
import com.javaboard.service.board.skin.LatestSkins;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The home page's board content: the newest posts of every board the visitor may list, then each group with a
 * widget per board drawn by the board's latest-post skin ({@link LatestSkins}). Only what shows is built (design
 * review 03, R01): the widgets of the first {@value #WIDGETS} boards in menu order on the default home page, or of the
 * boards the administrator placed ({@link HomeLayout}, anywhere in the menu), and the newest posts only when they show.
 * Each board's newest posts are kept once for both ({@link HomeCache}, R02), so a changed board is read again alone;
 * the newest-post list is those of the visitor's boards merged in memory. Boards not kept are read together (their
 * newest posts, then the authors of all of them at once; comment counts are kept on the posts). Every board is read
 * with the most posts any place shows, so one kept list serves them all.
 */
@Service
public class BoardHomeService {

    /** How many of the newest and of the popular posts show when the administrator gives no number. */
    static final int RECENT = 10;
    static final int WIDGETS = 12;

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final BoardRepository boards;
    private final LatestSkins skins;
    private final HomeCache cache;
    private final HomeLayout layout;
    private final HomePopularPosts popular;

    public BoardHomeService(BoardAccess access, ArticleQueryService articles, BoardRepository boards, LatestSkins skins,
                            HomeCache cache, HomeLayout layout, HomePopularPosts popular) {
        this.cache = cache;
        this.access = access;
        this.articles = articles;
        this.boards = boards;
        this.skins = skins;
        this.layout = layout;
        this.popular = popular;
    }

    /** One group of widgets on the home page. */
    public record GroupWidgets(String groupName, List<Widget> widgets) {
    }

    /**
     * One board's newest posts with the fragment of its latest-post skin (always from code) and what that fragment
     * needs besides the posts.
     */
    public record Widget(BoardMenu.Item board, List<ArticleRow> articles, String fragment, Map<String, Object> extras) {

        /** This widget with its first {@code count} posts (0: all it has). */
        Widget first(int count) {
            return count == 0 ? this : new Widget(board, HomeLayout.first(articles, count), fragment, extras);
        }
    }

    /** What the home page shows: {@code popular} only when the administrator placed it (empty otherwise). */
    public record Home(List<RecentArticle> recent, List<GroupWidgets> groups, List<RecentArticle> popular) {

        public Home(List<RecentArticle> recent, List<GroupWidgets> groups) {
            this(recent, groups, List.of());
        }
    }

    @Transactional(readOnly = true)
    public Home home(Authentication authentication) {
        return build(authentication, layout.placement(), null);
    }

    /**
     * The app's home: always the newest and the popular posts, and the newest {@code rows} posts (at most
     * {@value #RECENT}) of the given boards, or of the web home page's boards when none is given. No skin extras.
     */
    @Transactional(readOnly = true)
    public Home appHome(Authentication authentication, Set<String> boardCodes, int rows) {
        var web = layout.placement();
        // How many posts the web page shows is not the app's: it has its own number.
        var codes = !boardCodes.isEmpty() ? boardCodes : web != null ? web.boards().keySet() : null;
        var placement = codes == null ? null : new HomeLayout.Placement(
                codes.stream().collect(Collectors.toMap(code -> code, code -> 0)), RECENT, RECENT);
        var home = build(authentication, placement, Math.min(rows, RECENT));
        if (placement != null) {
            return home;
        }
        // The default web home page has no popular posts; the app always shows them.
        var listed = access.menu(authentication).stream().flatMap(group -> group.boards().stream())
                .map(BoardMenu.Item::id).collect(Collectors.toSet());
        return new Home(home.recent(), home.groups(), popular.on(listed, RECENT));
    }

    /** The home page for this placement (null: the default one); {@code appRows} set: that many posts, no extras. */
    private Home build(Authentication authentication, HomeLayout.Placement placement, Integer appRows) {
        // Before any post is read: what is read is kept only if no board changed meanwhile (HomeCache.generation).
        var generation = cache.generation();
        var menu = access.menu(authentication);
        var listed = menu.stream().flatMap(group -> group.boards().stream()).toList();
        // Each widget's board with how many posts it shows (0: as many as its skin).
        var widgetPosts = new LinkedHashMap<Long, Integer>();
        (placement == null ? listed.stream().limit(WIDGETS)
                : listed.stream().filter(board -> placement.boards().containsKey(board.code())))
                .forEach(board -> widgetPosts.put(board.id(), placement == null ? 0 : placement.boards().get(board.code())));
        int recentPosts = placement == null ? RECENT : placement.recent();
        boolean showsRecent = recentPosts > 0;
        var needed = new LinkedHashSet<>(widgetPosts.keySet());
        if (showsRecent) {
            listed.forEach(board -> needed.add(board.id()));
        }
        var entities = new Entities();
        var posts = posts(needed, entities, generation);
        var widgets = widgets(widgetPosts, posts, entities, authentication, generation, appRows);
        var groups = new ArrayList<GroupWidgets>();
        for (var group : menu) {
            var shown = group.boards().stream().filter(board -> widgets.containsKey(board.id()))
                    .map(board -> {
                        var built = widgets.get(board.id());
                        return new Widget(board, built.rows(), built.fragment(), built.extras());
                    }).toList();
            if (!shown.isEmpty()) {
                groups.add(new GroupWidgets(group.groupName(), shown));
            }
        }
        List<RecentArticle> recent = !showsRecent ? List.of() : listed.stream()
                .map(board -> posts.get(board.id())).filter(java.util.Objects::nonNull)
                .flatMap(kept -> kept.posts().stream()).sorted(RecentPost.NEWEST_FIRST).limit(recentPosts)
                .map(RecentPost::post).toList();
        List<RecentArticle> popularPosts = placement == null || placement.popular() == 0 ? List.of()
                : popular.on(listed.stream().map(BoardMenu.Item::id).collect(Collectors.toSet()), placement.popular());
        return new Home(recent, groups, popularPosts);
    }

    /**
     * Each board's newest posts: kept ones as they are, the others read together and kept (a board another home page
     * is reading at the same time is waited for, {@link HomeCache#posts(Collection, int, long, java.util.function.Function)}).
     */
    private Map<Long, HomeCache.BoardPosts> posts(Collection<Long> ids, Entities entities, long generation) {
        int asked = mostPosts();
        return cache.posts(ids, asked, generation, missing -> read(missing, asked, entities));
    }

    /**
     * The most of one board's posts any place of the web home page shows, at least {@value #RECENT}. The app asks for
     * the same, so the two do not read each other's kept posts again.
     */
    private int mostPosts() {
        var web = layout.placement();
        return web == null ? RECENT : Math.max(Math.max(RECENT, web.recent()),
                web.boards().values().stream().mapToInt(Integer::intValue).max().orElse(0));
    }

    /** These boards' newest posts read together (a board that is gone has none). */
    private Map<Long, HomeCache.BoardPosts> read(List<Long> missing, int asked, Entities entities) {
        var posts = new HashMap<Long, HomeCache.BoardPosts>();
        var limits = new LinkedHashMap<Long, Integer>();
        for (var board : entities.of(missing).values()) {
            // Boards that list only one's own posts (1:1 문의) share nothing: no newest posts and no widget.
            if (board.getListScope() == ListScope.ALL) {
                // Enough for both the newest-post list and the widget, whichever asks first.
                limits.put(board.getId(), Math.max(asked, skins.of(board.getLatestSkin()).posts()));
            }
        }
        var read = articles.newestPerBoard(limits);
        for (var id : missing) {
            var board = entities.get(id);
            if (board != null) {
                var kept = new HomeCache.BoardPosts(board.getListScope() == ListScope.ALL, board.getLatestSkin(),
                        asked, read.getOrDefault(id, List.of()));
                posts.put(id, kept);
            }
        }
        return posts;
    }

    /**
     * The widgets of these boards with how many posts each shows (0: as many as its skin), with what their skins add
     * (kept per board, number of posts and whether the visitor may read it).
     */
    private Map<Long, Built> widgets(Map<Long, Integer> boardPosts, Map<Long, HomeCache.BoardPosts> posts, Entities entities,
                                      Authentication authentication, long generation, Integer appRows) {
        var widgets = new HashMap<Long, Built>();
        var shown = boardPosts.keySet().stream().filter(id -> posts.containsKey(id) && posts.get(id).everyone()).toList();
        if (shown.isEmpty()) {
            return widgets;
        }
        var readable = appRows != null ? Set.<Long>of() : readableIds(authentication);
        for (var id : shown) {
            var kept = posts.get(id);
            var skin = skins.of(kept.latestSkin());
            if (appRows != null) {
                // The app draws its own boxes: no skin fragment or extras.
                widgets.put(id, new Built(kept.posts().stream().limit(appRows).map(post -> post.post().article())
                        .toList(), null, Map.of()));
                continue;
            }
            int count = boardPosts.get(id) == 0 ? skin.posts() : boardPosts.get(id);
            var rows = kept.posts().stream().limit(count).map(post -> post.post().article()).toList();
            var key = new HomeCache.ExtrasKey(id, readable.contains(id), count);
            var extras = cache.extras(key).orElse(null);
            if (extras == null) {
                var board = entities.of(shown).get(id);
                if (board == null) {
                    continue;
                }
                extras = skin.widgetExtras(board, rows, key.canRead());
                cache.putExtras(key, extras, generation);
            }
            widgets.put(id, new Built(rows, skin.widgetFragment(), extras));
        }
        return widgets;
    }

    /** A widget before it is given its menu entry. */
    private record Built(List<ArticleRow> rows, String fragment, Map<String, Object> extras) {
    }

    private Set<Long> readableIds(Authentication authentication) {
        return access.readable(authentication).stream().flatMap(group -> group.boards().stream())
                .map(BoardMenu.Item::id).collect(Collectors.toSet());
    }

    /**
     * The boards read in this request, only when something is not kept (what to read of a board, or a skin's
     * extras): one query for all the boards asked for at once, none when everything is kept.
     */
    private final class Entities {
        private final Map<Long, Board> read = new HashMap<>();
        private final Set<Long> asked = new java.util.HashSet<>();

        Map<Long, Board> of(Collection<Long> ids) {
            var missing = ids.stream().filter(id -> !asked.contains(id)).toList();
            if (!missing.isEmpty()) {
                boards.findAllById(missing).forEach(board -> read.put(board.getId(), board));
                asked.addAll(missing);
            }
            return read;
        }

        Board get(Long id) {
            return read.get(id);
        }
    }
}
