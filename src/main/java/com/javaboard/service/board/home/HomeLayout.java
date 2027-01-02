package com.javaboard.service.board.home;

import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Where the home page widgets go, when the administrator places them (site setting {@value #ROWS}): the page row by row
 * ({@link HomeRow}), a box as wide as both columns or two half boxes. A box ({@link HomeLine}) is {@value #RECENT} (the
 * newest posts of every board), {@value #POPULAR} (the popular posts of every board, {@link HomePopularPosts}), {@value #LINKS}
 * (오늘의 링크, {@link HomeLinks}; only where it is placed, user decision 2027-01-01, and on computers only), a board
 * code (its home widget, wherever the board is in the menu), each with how many posts it shows if a number follows, or
 * {@code banner:} and a banner group's code (a group of the banner slot HOME_COLUMN), on computers or phones only when
 * {@code :pc} or {@code :phone} follows. The two lists of every board have two forms (user decision 2026-12-27): those are
 * for a half box, whose titles need the room, without the posts' authors; {@value #RECENT_WIDE} and
 * {@value #POPULAR_WIDE} for a box as wide as both columns, with them. Empty: the default home page (newest posts, then
 * the widgets of the first boards by board group). {@link BoardHomeService} builds only what is placed
 * ({@link #placement()}); {@link #sections} lays it out with no query.
 */
@Component
public class HomeLayout implements SiteSettingDefinitions {

    public static final String ROWS = "home.rows";
    public static final String RECENT = "recent";
    public static final String POPULAR = "popular";
    public static final String RECENT_WIDE = "recent2";
    public static final String POPULAR_WIDE = "popular2";

    public static final String LINKS = "links";
    /** What a line may say instead of a board's code, so no new board takes one of them as its code. */
    public static final List<String> WORDS = List.of(RECENT, RECENT_WIDE, POPULAR, POPULAR_WIDE, LINKS);

    private static final String REFUSED = "줄마다 recent, recent2, popular, popular2, links(글 수 없이), 게시판 영문 주소(뒤에 글 수 1~" + HomeLine.MAX_POSTS
            + "을 띄어 쓸 수 있음, 예: recent 20)나 banner:코드(첫 화면 상자 사이의 배너. 배너 그룹 창에서 자리를 누르면 저절로 적힘. 뒤에 :pc나 :phone을 붙이면 그 화면에만)를 하나(긴 상자) 쓰거나, 가운데 |를 넣어 둘(왼쪽 | 오른쪽)을 쓰세요.";

    private final ColumnBanners banners;
    private final HomeLinks links;
    private final BoardDirectory boards;
    private final CachedSetting<List<HomeRow>> rows;

    public HomeLayout(SettingCache settings, ColumnBanners banners, HomeLinks links, BoardDirectory boards) {
        this.banners = banners;
        this.links = links;
        this.boards = boards;
        this.rows = settings.of(ROWS, value -> Optional.of(HomeRow.all(value)), List.of());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(ROWS, "STRING", "", "첫 화면 배치(한 줄이 화면 한 줄). 하나만 쓰면 긴 상자, 가운데 |를 넣으면 반 칸 둘(예: recent | free). "
                + "긴 상자는 recent2·popular2, 반 칸은 recent·popular(글쓴이 없이), 오늘의 링크 links(PC만), 게시판 영문 주소, "
                + "banner:코드(배너 그룹 창에서 자리를 누르면 적힘, :pc·:phone은 그 화면만). "
                + "한 칸 띄고 글 수(1~30, 안 쓰면 10, 게시판은 스킨대로). 비우면 기본 첫 화면",
                HomeLayout::checked, REFUSED));
    }

    /** The setting as stored; empty when a line is not understood. What the lines name is looked at by {@link PlacedNames}. */
    private static Optional<String> checked(String value) {
        return HomeRow.checked(value).filter(text -> HomeRow.all(text).stream().flatMap(HomeRow::boxes)
                .noneMatch(line -> links(line) && line.posts() != 0));
    }

    /** Whether what the line names is there: a board, open or not, or a banner group that shows in the home columns. */
    boolean known(HomeLine line) {
        return line.banner() ? banners.isColumnGroup(line.code())
                : WORDS.contains(line.code()) || boards.byCode(line.code()).isPresent();
    }

    /**
     * One box: the newest posts ({@code recent}) or the popular posts ({@code popular}), with their {@code authors} or
     * without, a board's widget, the code of a banner group ({@code banner}); the others are null. Or the box of 오늘의 링크 ({@code links}).
     */
    public record Cell(List<RecentArticle> recent, List<RecentArticle> popular, boolean authors,
                       BoardHomeService.Widget widget, String banner, boolean links) {

        static Cell recent(List<RecentArticle> posts, boolean authors) {
            return new Cell(posts, null, authors, null, null, false);
        }

        static Cell popular(List<RecentArticle> posts, boolean authors) {
            return new Cell(null, posts, authors, null, null, false);
        }

        static Cell board(BoardHomeService.Widget widget) {
            return new Cell(null, null, false, widget, null, false);
        }

        static Cell banner(String group) {
            return new Cell(null, null, false, null, group, false);
        }

        static Cell linksOfTheDay() {
            return new Cell(null, null, false, null, null, true);
        }
    }

    /**
     * What the administrator placed: the boards (codes) whose widgets show with how many posts each (0: as many as its
     * latest-post skin shows), and how many of the newest and of the popular posts (0: not placed).
     */
    public record Placement(Map<String, Integer> boards, int recent, int popular) {
    }

    /** The placed page row by row; empty for the default home page. */
    List<HomeRow> rows() {
        return rows.get();
    }

    /** What is placed on the home page; null when nothing is (the default home page). */
    public Placement placement() {
        var placedRows = rows.get();
        if (placedRows.isEmpty()) {
            return null;
        }
        var lines = placedRows.stream().flatMap(HomeRow::boxes).toList();
        // The same board or list placed twice is built once, with the most posts one of its places shows.
        var posts = new HashMap<String, Integer>();
        lines.stream().filter(line -> !line.banner() && !links(line))
                .forEach(line -> posts.merge(shown(line), postsOf(line), Math::max));
        int recent = Optional.ofNullable(posts.remove(RECENT)).orElse(0);
        int popular = Optional.ofNullable(posts.remove(POPULAR)).orElse(0);
        return new Placement(Map.copyOf(posts), recent, popular);
    }

    private static boolean links(HomeLine line) {
        return !line.banner() && LINKS.equals(line.code());
    }

    /** Whether the home page has the box of 오늘의 링크 on computers: it is placed and there is one. */
    public boolean showsLinks() {
        return links.kept() && rows.get().stream().flatMap(HomeRow::boxes).anyMatch(HomeLayout::links);
    }

    /** What the line shows: {@link #RECENT} or {@link #POPULAR} in either form, or a board's code. */
    private static String shown(HomeLine line) {
        return switch (line.code()) {
            case RECENT_WIDE -> RECENT;
            case POPULAR_WIDE -> POPULAR;
            default -> line.code();
        };
    }

    /** Whether the line is a list of posts in the form with their authors. */
    private static boolean authors(HomeLine line) {
        return !line.code().equals(shown(line));
    }

    /** How many posts the line shows; 0 for a board without a number (its skin says). */
    private static int postsOf(HomeLine line) {
        boolean list = RECENT.equals(shown(line)) || POPULAR.equals(shown(line));
        return line.posts() == 0 && list ? BoardHomeService.RECENT : line.posts();
    }

    /**
     * A part of the home page, top to bottom: one box as wide as the page ({@code wide}), or columns side by side
     * (one in a phone's own order on a phone).
     */
    public record Section(boolean wide, List<List<Cell>> columns) {
    }

    /**
     * The placed home page; null when nothing is placed (the default home page). A phone shows one column: the rows as
     * written, each row's left box first.
     */
    public List<Section> sections(BoardHomeService.Home home, boolean phone) {
        var placedRows = rows.get();
        if (placedRows.isEmpty()) {
            return null;
        }
        var widgets = new LinkedHashMap<String, BoardHomeService.Widget>();
        home.groups().forEach(group -> group.widgets().forEach(widget -> widgets.put(widget.board().code(), widget)));
        var screen = phone ? BannerScreen.PHONE : BannerScreen.PC;
        var sections = new ArrayList<Section>();
        for (var row : placedRows) {
            var halves = row.wide() ? List.of(row.left()) : List.of(row.left(), row.right());
            var section = new Section(row.wide(), halves.stream().map(half -> cells(half, screen, home, widgets)).toList());
            // Nothing of the row is for this visitor (a board they may not list, no banner now): no empty row.
            if (section.columns().stream().allMatch(List::isEmpty)) {
                continue;
            }
            if (!section.wide() && !sections.isEmpty() && !sections.getLast().wide()) {
                // Half boxes under half boxes stack in the same two columns, so a short box leaves no hole under it.
                var above = sections.removeLast();
                section = new Section(false, phone ? List.of(joined(above.columns().getFirst(), leftFirst(section)))
                        : List.of(joined(above.columns().get(0), section.columns().get(0)),
                                joined(above.columns().get(1), section.columns().get(1))));
            } else if (!section.wide() && phone) {
                section = new Section(false, List.of(leftFirst(section)));
            }
            sections.add(section);
        }
        return sections;
    }

    /**
     * A phone's home page (user decision 2026-12-28): one list of the newest posts, with the first banner group placed
     * for a phone after its {@code first} posts and the others ({@code banners}) after the {@code rest}.
     */
    public record PhoneHome(List<RecentArticle> first, List<String> banners, List<RecentArticle> rest) {
    }

    /** The phone's home page; null when the administrator placed boxes without the newest posts: they show as placed. */
    public PhoneHome phone(BoardHomeService.Home home) {
        var placement = placement();
        if (placement != null && placement.recent() == 0) {
            return null;
        }
        var banner = rows.get().stream().flatMap(HomeRow::boxes)
                .filter(line -> line.banner() && line.on(BannerScreen.PHONE) && banners.takesRoomInColumn(line.code()))
                .map(HomeLine::code).toList();
        var posts = first(home.recent(), BoardHomeService.PHONE_RECENT);
        var above = first(posts, BoardHomeService.PHONE_ABOVE_BANNER);
        return new PhoneHome(above, banner, posts.subList(above.size(), posts.size()));
    }

    private static List<Cell> leftFirst(Section row) {
        return joined(row.columns().get(0), row.columns().get(1));
    }

    private static List<Cell> joined(List<Cell> first, List<Cell> then) {
        return Stream.concat(first.stream(), then.stream()).toList();
    }

    private List<Cell> cells(List<HomeLine> lines, BannerScreen screen, BoardHomeService.Home home,
                             Map<String, BoardHomeService.Widget> widgets) {
        var cells = new ArrayList<Cell>();
        for (var line : lines) {
            if (line.banner()) {
                // A group with nothing to show now leaves no empty row.
                if (line.on(screen) && banners.takesRoomInColumn(line.code())) {
                    cells.add(Cell.banner(line.code()));
                }
            } else if (links(line)) {
                if (screen == BannerScreen.PC && links.kept()) {
                    cells.add(Cell.linksOfTheDay());
                }
            } else if (RECENT.equals(shown(line))) {
                cells.add(Cell.recent(first(home.recent(), postsOf(line)), authors(line)));
            } else if (POPULAR.equals(shown(line))) {
                cells.add(Cell.popular(first(home.popular(), postsOf(line)), authors(line)));
            } else if (widgets.containsKey(line.code())) {
                cells.add(Cell.board(widgets.get(line.code()).first(line.posts())));
            }
        }
        return cells;
    }

    static <T> List<T> first(List<T> posts, int count) {
        return posts.size() <= count ? posts : posts.subList(0, count);
    }
}
