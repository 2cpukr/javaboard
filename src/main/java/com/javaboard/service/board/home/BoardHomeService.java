package com.javaboard.service.board.home;

import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.GeneralPosts;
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
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The home page's board content: the newest posts of every board the visitor may list, then each group with a
 * widget per board drawn by the board's latest-post skin ({@link LatestSkins}). Only what shows is built (design
 * review 03, R01): the widgets of the first {@value #WIDGETS} boards in menu order on the default home page, or of the
 * boards the administrator placed ({@link HomeLayout}, anywhere in the menu), and the newest posts only when they show.
 * Each board's newest posts are kept once for both ({@link HomeCache}, R02), so a changed board is read again alone;
 * the newest-post list is those of the visitor's boards merged in memory. Boards not kept are read together (their
 * newest posts, then the authors of all of them at once; comment counts are kept on the posts). Every board is read
 * with the most posts any place shows, so one kept list serves them all. A 중고장터 a member narrowed to "일반판매" shows
 * without its sellers' posts here too ({@link GeneralPosts}).
 */
@Service
public class BoardHomeService {

    /** How many of the newest and of the popular posts show when the administrator gives no number. */
    static final int RECENT = 10;
    static final int WIDGETS = 12;
    /** A phone's home page is one list of the newest posts ({@link HomeLayout#phone}): how many, and how many before its banner. */
    static final int PHONE_RECENT = 20;
    static final int PHONE_ABOVE_BANNER = 8;

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final BoardRepository boards;
    private final LatestSkins skins;
    private final HomeCache cache;
    private final HomeLayout layout;
    private final HomePopularPosts popular;
    private final GeneralPosts generalPosts;

    public BoardHomeService(BoardAccess access, ArticleQueryService articles, BoardRepository boards, LatestSkins skins,
                            HomeCache cache, HomeLayout layout, HomePopularPosts popular,
                            GeneralPosts generalPosts) {
        this.generalPosts = generalPosts;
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

    /**
     * What the home page shows: {@code recent} at least as many as a phone lists, {@code popular} only when the
     * administrator placed it (empty otherwise).
     */
    public record Home(List<RecentArticle> recent, List<GroupWidgets> groups, List<RecentArticle> popular) {

        /** The newest posts of the default home page's box. */
        public List<RecentArticle> recentBox() {
            return HomeLayout.first(recent, RECENT);
        }

        public Home(List<RecentArticle> recent, List<GroupWidgets> groups) {
            this(recent, groups, List.of());
        }
    }

    @Transactional(readOnly = true)
    public Home home(Authentication authentication) {
        return build(authentication, layout.placement());
    }

    /** What the app's home shows: {@code newest} is each board's newest post in menu order, for its board tab. */
    public record AppHome(List<RecentArticle> recent, List<RecentArticle> popular, List<RecentArticle> newest) {
    }

    /**
     * The app's home: always the newest and the popular posts, whatever the web home page shows, and the newest post
     * of every board the viewer may list (none of an empty board and of those that list only one's own posts).
     */
    @Transactional(readOnly = true)
    public AppHome appHome(Authentication authentication) {
        // Before any post is read, as in build().
        var generation = cache.generation();
        var listed = listed(access.menu(authentication));
        var ids = listed.stream().map(BoardMenu.Item::id).toList();
        var posts = posts(ids, generalPosts.narrowed(authentication, ids), new Entities(), generation);
        return new AppHome(newest(listed, posts, RECENT), popular.on(ids, RECENT),
                kept(listed, posts).flatMap(board -> board.posts().stream().limit(1)).map(RecentPost::post).toList());
    }

    private static List<BoardMenu.Item> listed(List<BoardMenu> menu) {
        return menu.stream().flatMap(group -> group.boards().stream()).toList();
    }

    /** What is kept of these boards, in their order (a board that is gone has nothing). */
    private static Stream<HomeCache.BoardPosts> kept(List<BoardMenu.Item> listed, Map<Long, HomeCache.BoardPosts> posts) {
        return listed.stream().map(board -> posts.get(board.id())).filter(Objects::nonNull);
    }

    /** The newest posts of these boards together. */
    private static List<RecentArticle> newest(List<BoardMenu.Item> listed, Map<Long, HomeCache.BoardPosts> posts, int count) {
        return kept(listed, posts).flatMap(board -> board.posts().stream()).sorted(RecentPost.NEWEST_FIRST).limit(count)
                .map(RecentPost::post).toList();
    }

    /** The home page for this placement (null: the default one). */
    private Home build(Authentication authentication, HomeLayout.Placement placement) {
        // Before any post is read: what is read is kept only if no board changed meanwhile (HomeCache.generation).
        var generation = cache.generation();
        var menu = access.menu(authentication);
        var listed = listed(menu);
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
        var narrowed = generalPosts.narrowed(authentication, needed);
        var posts = posts(needed, narrowed, entities, generation);
        var widgets = widgets(widgetPosts, posts, narrowed, entities, authentication, generation);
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
        List<RecentArticle> recent = showsRecent ? newest(listed, posts, Math.max(PHONE_RECENT, recentPosts)) : List.of();
        List<RecentArticle> popularPosts = placement == null || placement.popular() == 0 ? List.of()
                : popular.on(listed.stream().map(BoardMenu.Item::id).collect(Collectors.toSet()), placement.popular());
        return new Home(recent, groups, popularPosts);
    }

    /**
     * Each board's newest posts: kept ones as they are, the others read together and kept (a board another home page
     * is reading at the same time is waited for, {@link HomeCache#posts(Collection, int, long, java.util.function.Function)}); the {@code narrowed} ones without their sellers'.
     */
    private Map<Long, HomeCache.BoardPosts> posts(Collection<Long> ids, Set<Long> narrowed, Entities entities, long generation) {
        int asked = mostPosts();
        var posts = cache.posts(ids, asked, generation, missing -> read(missing, asked, entities));
        narrowed.forEach(id -> posts.computeIfPresent(id, (board, kept) -> kept.narrowed()));
        return posts;
    }

    /**
     * The most of one board's posts any place of the web home page shows, at least the {@value #PHONE_RECENT} of a phone.
     * The app asks for the same, so the two do not read each other's kept posts again.
     */
    private int mostPosts() {
        var web = layout.placement();
        return web == null ? PHONE_RECENT : Math.max(Math.max(PHONE_RECENT, web.recent()),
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
                var newest = read.getOrDefault(id, List.<RecentPost>of());
                var general = limits.containsKey(id) && generalPosts.hasSellers(board)
                        ? articles.recentPosts(generalPosts.newest(board, limits.get(id))) : newest;
                var kept = new HomeCache.BoardPosts(board.getListScope() == ListScope.ALL, board.getLatestSkin(),
                        asked, newest, general);
                posts.put(id, kept);
            }
        }
        return posts;
    }

    /**
     * The widgets of these boards with how many posts each shows (0: as many as its skin), with what their skins add
     * (kept per board, number of posts, whether the visitor may read it and whether it is narrowed).
     */
    private Map<Long, Built> widgets(Map<Long, Integer> boardPosts, Map<Long, HomeCache.BoardPosts> posts, Set<Long> narrowed, Entities entities,
                                      Authentication authentication, long generation) {
        var widgets = new HashMap<Long, Built>();
        var shown = boardPosts.keySet().stream().filter(id -> posts.containsKey(id) && posts.get(id).everyone()).toList();
        if (shown.isEmpty()) {
            return widgets;
        }
        var readable = readableIds(authentication);
        for (var id : shown) {
            var kept = posts.get(id);
            var skin = skins.of(kept.latestSkin());
            int count = boardPosts.get(id) == 0 ? skin.posts() : boardPosts.get(id);
            var rows = kept.posts().stream().limit(count).map(post -> post.post().article()).toList();
            var key = new HomeCache.ExtrasKey(id, readable.contains(id), count, narrowed.contains(id));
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
