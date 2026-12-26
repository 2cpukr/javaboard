package com.javaboard.service.board.home;

import com.javaboard.service.board.ArticleQueryService.RecentArticle;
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
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Where the home page widgets go, when the administrator places them (site settings {@value #LEFT}, {@value #RIGHT}):
 * two columns, one entry per line, top to bottom ({@link HomeLine}): {@value #RECENT} (the newest posts of every
 * board), {@value #POPULAR} (the popular posts of every board, {@link HomePopularPosts}), a board code (its home
 * widget, wherever the board is in the menu), each with how many posts it shows if a number follows, or
 * {@code banner:} and a banner group's code (a group of the banner slot HOME_COLUMN). Site setting {@value #ROWS}
 * instead lists the page row by row ({@link HomeRow}), so a box may be as wide as both columns anywhere; once it has a
 * line the two columns' settings are not used. All empty: the default home page
 * (newest posts, then the widgets of the first boards by board group). {@link BoardHomeService} builds only what is
 * placed ({@link #placement()}); {@link #sections} lays it out with no query.
 */
@Component
public class HomeLayout implements SiteSettingDefinitions {

    public static final String ROWS = "home.rows";
    public static final String LEFT = "home.left";
    public static final String RIGHT = "home.right";
    public static final String RECENT = "recent";
    public static final String POPULAR = "popular";

    private static final String BOXES = "recent, popular, 게시판 코드(뒤에 글 수 1~" + HomeLine.MAX_POSTS
            + "을 띄어 쓸 수 있음, 예: recent 20)나 banner:배너그룹코드";
    private static final String REFUSED = "줄마다 " + BOXES + "를 쓰세요.";
    private static final String ROWS_REFUSED = "줄마다 " + BOXES + "를 하나(긴 상자) 쓰거나, 가운데 |를 넣어 둘(왼쪽 | 오른쪽)을 쓰세요.";

    private final ColumnBanners banners;
    private final CachedSetting<List<HomeRow>> rows;
    private final CachedSetting<List<HomeLine>> left;
    private final CachedSetting<List<HomeLine>> right;

    public HomeLayout(SettingCache settings, ColumnBanners banners) {
        this.banners = banners;
        this.rows = settings.of(ROWS, value -> Optional.of(HomeRow.all(value)), List.of());
        this.left = settings.of(LEFT, value -> Optional.of(HomeLine.all(value)), List.of());
        this.right = settings.of(RIGHT, value -> Optional.of(HomeLine.all(value)), List.of());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(ROWS, "STRING", "", "첫 화면 배치(한 줄이 화면 한 줄, 위에서부터). 하나만 쓰면 긴 상자(예: gallery 8), 가운데 |를 넣으면 반 칸 둘(예: free | qna). 쓸 수 있는 것은 home.left와 같음. 비우면 home.left·home.right대로",
                        HomeRow::checked, ROWS_REFUSED),
                column(LEFT, "첫 화면 왼쪽 칸(한 줄에 하나, 위에서부터): recent(전체 최근 글), popular(전체 인기글), 게시판 코드, banner:배너그룹코드. 뒤에 숫자를 쓰면 글 수(예: recent 20, 1~30). 왼쪽·오른쪽 모두 비우면 기본 첫 화면(메뉴 앞 12개 게시판)"),
                column(RIGHT, "첫 화면 오른쪽 칸(한 줄에 하나, 위에서부터): recent(전체 최근 글), popular(전체 인기글), 게시판 코드, banner:배너그룹코드. 뒤에 숫자를 쓰면 글 수(예: popular 10, 1~30)"));
    }

    private static SiteSettingDefinition column(String key, String description) {
        return new SiteSettingDefinition(key, "STRING", "", description, HomeLine::checked, REFUSED);
    }

    /** What a place of a column can hold, in the order a phone shows them ({@link #inPhoneOrder}). */
    public enum Kind { RECENT, POPULAR, BANNER, BOARD }

    /**
     * One place of a column: the newest posts ({@code recent}), the popular posts ({@code popular}), a board's widget
     * or the code of a banner group ({@code banner}); the others are null.
     */
    public record Cell(Kind kind, List<RecentArticle> recent, List<RecentArticle> popular,
                       BoardHomeService.Widget widget, String banner) {

        static Cell recent(List<RecentArticle> posts) {
            return new Cell(Kind.RECENT, posts, null, null, null);
        }

        static Cell popular(List<RecentArticle> posts) {
            return new Cell(Kind.POPULAR, null, posts, null, null);
        }

        static Cell board(BoardHomeService.Widget widget) {
            return new Cell(Kind.BOARD, null, null, widget, null);
        }

        static Cell banner(String group) {
            return new Cell(Kind.BANNER, null, null, null, group);
        }
    }

    /**
     * What the administrator placed: the boards (codes) whose widgets show with how many posts each (0: as many as its
     * latest-post skin shows), and how many of the newest and of the popular posts (0: not placed).
     */
    public record Placement(Map<String, Integer> boards, int recent, int popular) {
    }

    /**
     * The placed page row by row: {@value #ROWS}, or the two columns side by side (their boxes stack the same way, since
     * half rows share columns); empty for the default home page.
     */
    List<HomeRow> rows() {
        var placedRows = rows.get();
        if (!placedRows.isEmpty()) {
            return placedRows;
        }
        var leftLines = left.get();
        var rightLines = right.get();
        return IntStream.range(0, Math.max(leftLines.size(), rightLines.size()))
                .mapToObj(at -> HomeRow.halves(at < leftLines.size() ? leftLines.get(at) : null,
                        at < rightLines.size() ? rightLines.get(at) : null)).toList();
    }

    /** What is placed on the home page; null when nothing is (the default home page). */
    public Placement placement() {
        var placedRows = rows.get();
        var lines = placedRows.isEmpty() ? Stream.concat(left.get().stream(), right.get().stream()).toList()
                : placedRows.stream().flatMap(HomeRow::boxes).toList();
        if (lines.isEmpty()) {
            return null;
        }
        // The same board or list placed twice is built once, with the most posts one of its places shows.
        var posts = new HashMap<String, Integer>();
        lines.stream().filter(line -> !line.banner())
                .forEach(line -> posts.merge(line.code(), postsOf(line), Math::max));
        int recent = Optional.ofNullable(posts.remove(RECENT)).orElse(0);
        int popular = Optional.ofNullable(posts.remove(POPULAR)).orElse(0);
        return new Placement(Map.copyOf(posts), recent, popular);
    }

    /** How many posts the line shows; 0 for a board without a number (its skin says). */
    private static int postsOf(HomeLine line) {
        boolean list = RECENT.equals(line.code()) || POPULAR.equals(line.code());
        return line.posts() == 0 && list ? BoardHomeService.RECENT : line.posts();
    }

    /**
     * A part of the home page, top to bottom: one box as wide as the page ({@code wide}), or columns side by side
     * (one in a phone's own order on a phone).
     */
    public record Section(boolean wide, List<List<Cell>> columns) {
    }

    /**
     * The placed home page; null when nothing is placed (the default home page). A phone shows one column: the rows of
     * {@value #ROWS} as written, each row's left box first, or the two columns' boxes by kind ({@link #inPhoneOrder}).
     */
    public List<Section> sections(BoardHomeService.Home home, boolean phone) {
        var placedRows = rows.get();
        var leftLines = left.get();
        var rightLines = right.get();
        if (placedRows.isEmpty() && leftLines.isEmpty() && rightLines.isEmpty()) {
            return null;
        }
        var widgets = new LinkedHashMap<String, BoardHomeService.Widget>();
        home.groups().forEach(group -> group.widgets().forEach(widget -> widgets.put(widget.board().code(), widget)));
        if (placedRows.isEmpty()) {
            var columns = List.of(cells(leftLines, home, widgets), cells(rightLines, home, widgets));
            return List.of(new Section(false, phone ? inPhoneOrder(columns) : columns));
        }
        var sections = new ArrayList<Section>();
        for (var row : placedRows) {
            var section = new Section(row.wide(), row.wide() ? List.of(cells(row.left(), home, widgets))
                    : List.of(cells(row.left(), home, widgets), cells(row.right(), home, widgets)));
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

    private static List<Cell> leftFirst(Section row) {
        return joined(row.columns().get(0), row.columns().get(1));
    }

    private static List<Cell> joined(List<Cell> first, List<Cell> then) {
        return Stream.concat(first.stream(), then.stream()).toList();
    }

    private List<Cell> cells(List<HomeLine> lines, BoardHomeService.Home home,
                                    Map<String, BoardHomeService.Widget> widgets) {
        var cells = new ArrayList<Cell>();
        for (var line : lines) {
            if (line.banner()) {
                // A group with nothing to show now leaves no empty row.
                if (banners.takesRoomInColumn(line.code())) {
                    cells.add(Cell.banner(line.code()));
                }
            } else if (RECENT.equals(line.code())) {
                cells.add(Cell.recent(first(home.recent(), postsOf(line))));
            } else if (POPULAR.equals(line.code())) {
                cells.add(Cell.popular(first(home.popular(), postsOf(line))));
            } else if (widgets.containsKey(line.code())) {
                cells.add(Cell.board(widgets.get(line.code()).first(line.posts())));
            }
        }
        return cells;
    }

    static <T> List<T> first(List<T> posts, int count) {
        return posts.size() <= count ? posts : posts.subList(0, count);
    }

    /**
     * The columns as a phone shows them, in one: the newest posts, the popular posts, the banners, then the boards,
     * each row's left one first. (Column after column would leave the right one below every board of the left.)
     */
    private static List<List<Cell>> inPhoneOrder(List<List<Cell>> columns) {
        var cells = new ArrayList<Cell>();
        for (var kind : Kind.values()) {
            var ofKind = columns.stream().map(column -> column.stream().filter(cell -> cell.kind() == kind)
                    .toList()).toList();
            int rows = ofKind.stream().mapToInt(List::size).max().orElse(0);
            for (int row = 0; row < rows; row++) {
                for (var column : ofKind) {
                    if (row < column.size()) {
                        cells.add(column.get(row));
                    }
                }
            }
        }
        return List.of(cells);
    }
}
