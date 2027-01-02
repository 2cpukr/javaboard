package com.javaboard.service.board.home;

import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The menu bar (site.menu) and the home page (home.rows) the administrator arranges. */
class SiteMenuTest {

    private static final List<BoardMenu> READABLE = List.of(new BoardMenu(1L, "일반", List.of(
            new BoardMenu.Item(1L, "free", "자유게시판", true), new BoardMenu.Item(2L, "qna", "QnA", true))));

    private final SiteSettingRepository settings = mock(SiteSettingRepository.class);

    private boolean linksKept = true;

    /** The layout with only the banner group "side" having something to show. */
    private HomeLayout layout() {
        var banners = mock(ColumnBanners.class);
        when(banners.takesRoomInColumn("side")).thenReturn(true);
        return new HomeLayout(new SettingCache(settings, Duration.ZERO), banners, () -> linksKept, mock(BoardDirectory.class));
    }

    private void set(String key, String value) {
        when(settings.findById(key)).thenReturn(Optional.ofNullable(value).map(v -> new SiteSetting(key, v, "STRING", "")));
    }

    @Test
    void theMenuBarFollowsTheLinesAndLeavesOutUnlistedAndUnreadableBoards() {
        set(SiteMenu.KEY, "qna\n# 커뮤니티\n출석체크 | /attendance\nsecret\nfree\n# 빈 그룹\nsecret\n");
        var groups = new SiteMenu(new SettingCache(settings, Duration.ZERO)).groups(READABLE);
        assertThat(groups).containsExactly(
                new SiteMenu.Group(null, List.of(new SiteMenu.Link("QnA", "/boards/qna", "qna"))),
                new SiteMenu.Group("커뮤니티", List.of(new SiteMenu.Link("출석체크", "/attendance", null),
                        new SiteMenu.Link("자유게시판", "/boards/free", "free"))));
    }

    @Test
    void aPageWithoutTheLayoutModelShowsOnlyTheMenusOwnLinks() {
        set(SiteMenu.KEY, "free\n출석체크 | /attendance\n");
        assertThat(new SiteMenu(new SettingCache(settings, Duration.ZERO)).groups(null)).containsExactly(
                new SiteMenu.Group(null, List.of(new SiteMenu.Link("출석체크", "/attendance", null))));
    }

    @Test
    void anEmptyMenuBarMeansTheDefaultMenu() {
        set(SiteMenu.KEY, null);
        assertThat(new SiteMenu(new SettingCache(settings, Duration.ZERO)).groups(READABLE)).isNull();
    }

    @Test
    void onlyBoardCodesAndNamedPathsOrWebAddressesAreSaved() {
        assertThat(SiteMenu.valid("# 그룹\nfree\n출석 | /attendance\n외부 | https://example.com")).isTrue();
        assertThat(SiteMenu.valid("#")).isFalse();
        assertThat(SiteMenu.valid("출석 | javascript:alert(1)")).isFalse();
        assertThat(SiteMenu.valid(" | /x")).isFalse();
        assertThat(SiteMenu.valid("자유 게시판")).isFalse();
    }

    @Test
    void thePlacementNamesTheBoardsToBuildAndWhetherTheNewestPostsShow() {
        set(HomeLayout.ROWS, "free | free\nqna |");
        assertThat(layout().placement())
                .isEqualTo(new HomeLayout.Placement(Map.of("free", 0, "qna", 0), 0, 0));

        set(HomeLayout.ROWS, "free\nrecent");
        assertThat(layout().placement().recent()).isEqualTo(10);

        set(HomeLayout.ROWS, "recent 20 | popular\nfree 7 | free 10\nbanner:side");
        assertThat(layout().placement())
                .as("a board placed twice is built once, with the most posts")
                .isEqualTo(new HomeLayout.Placement(Map.of("free", 10), 20, 10));

        set(HomeLayout.ROWS, "recent2 15\nrecent | popular 3\npopular2 7");
        assertThat(layout().placement()).as("the two forms of a list are one list")
                .isEqualTo(new HomeLayout.Placement(Map.of(), 15, 7));

        for (var none : new String[]{null, ""}) {
            set(HomeLayout.ROWS, none);
            assertThat(layout().placement()).as("default home page").isNull();
            assertThat(layout().sections(new BoardHomeService.Home(List.of(), List.of()), false)).isNull();
        }
    }

    /** User decision 2026-12-28: one list of the newest posts, the first banner placed for a phone within it and the others under it. */
    @Test
    void aPhoneShowsTheNewestPostsAndTheBannersPlacedForIt() {
        var posts = IntStream.range(0, 25).mapToObj(number -> new ArticleQueryService.RecentArticle((long) number, "free", "자유게시판", null)).toList();
        var home = new BoardHomeService.Home(posts, List.of());
        set(HomeLayout.ROWS, "banner:over\nbanner:side:pc\nfree | banner:side\nrecent 5\npopular | banner:side:phone");
        assertThat(layout().phone(home)).as("not a group with no banner now or on wide screens only").isEqualTo(
                new HomeLayout.PhoneHome(posts.subList(0, 8), List.of("side", "side"), posts.subList(8, 20)));

        set(HomeLayout.ROWS, "");
        assertThat(layout().phone(home)).as("the default home page").isEqualTo(
                new HomeLayout.PhoneHome(posts.subList(0, 8), List.of(), posts.subList(8, 20)));
        assertThat(layout().phone(new BoardHomeService.Home(posts.subList(0, 3), List.of()))).as("a new site").isEqualTo(
                new HomeLayout.PhoneHome(posts.subList(0, 3), List.of(), List.of()));

        set(HomeLayout.ROWS, "free | qna\npopular");
        assertThat(layout().phone(home)).as("placed without the newest posts: as placed").isNull();
    }

    @Test
    void homeRowsAreAWideBoxOrTwoHalves() {
        assertThat(HomeRow.checked("recent  5\nfree|qna 7\n\n gallery 8\nfree |\n| banner: Side"))
                .contains("recent 5\nfree | qna 7\ngallery 8\nfree |\n| banner:side");
        assertThat(HomeRow.checked("recent2  20\npopular2\nrecent 2 | popular")).as("recent 2: two posts, not the wide form")
                .contains("recent2 20\npopular2\nrecent 2 | popular");
        assertThat(HomeRow.checked("banner:side:PC\nfree | banner: Side : phone")).contains("banner:side:pc\nfree | banner:side:phone");
        assertThat(HomeRow.checked("")).contains("");
        for (var refused : List.of("|", "free | qna | recent", "free | 자유", "free qna", "recent 0", "recent 31", "recent 100",
                "recent many", "free 1 2", "자유 10", "banner:", "banner:a b", "banner:side 3", "banner:<b>", "banner:side:app",
                "banner:side:", "banner:side:pc:phone", "free:pc")) {
            assertThat(HomeRow.checked("free\n" + refused)).as(refused).isEmpty();
        }
    }

    @Test
    void homeRowsShowInOrderAndHalvesUnderHalvesShareTheirColumns() {
        set(HomeLayout.ROWS, "recent 5\nfree | qna\nnone |\nbanner:side | popular 3\nnone\nbanner:over\nfree 8");
        var layout = layout();
        var widgets = READABLE.get(0).boards().stream()
                .map(board -> new BoardHomeService.Widget(board, List.<ArticleRow>of(), "f", Map.of())).toList();
        var home = new BoardHomeService.Home(List.of(), List.of(new BoardHomeService.GroupWidgets("일반", widgets)));
        var free = HomeLayout.Cell.board(widgets.get(0));
        var qna = HomeLayout.Cell.board(widgets.get(1));
        var recent = new HomeLayout.Section(true, List.of(List.of(HomeLayout.Cell.recent(List.of(), false))));
        var last = new HomeLayout.Section(true, List.of(List.of(free)));
        var side = HomeLayout.Cell.banner("side");
        var popular = HomeLayout.Cell.popular(List.of(), false);

        assertThat(layout.placement()).isEqualTo(new HomeLayout.Placement(Map.of("free", 8, "qna", 0, "none", 0), 5, 3));
        assertThat(layout.sections(home, false)).as("a board the visitor may not see or a group with no banner now leaves no row").containsExactly(recent,
                new HomeLayout.Section(false, List.of(List.of(free, side), List.of(qna, popular))), last);
        assertThat(layout.sections(home, true)).as("a phone: as written, left first").containsExactly(recent,
                new HomeLayout.Section(false, List.of(List.of(free, qna, side, popular))), last);

        // A group's place on one kind of screen only.
        set(HomeLayout.ROWS, "banner:side:pc\nfree | banner:side:phone\nbanner:side:phone");
        var alone = new HomeLayout.Section(true, List.of(List.of(side)));
        assertThat(layout.sections(home, false)).containsExactly(alone, new HomeLayout.Section(false, List.of(List.of(free), List.of())));
        assertThat(layout.sections(home, true)).containsExactly(new HomeLayout.Section(false, List.of(List.of(free, side))), alone);
    }

    /** User decision 2027-01-01: 오늘의 링크 only where "links" is placed, wide or half, and not on a phone. */
    @Test
    void theLinksOfTheDayStandOnlyWhereTheyArePlaced() {
        var home = new BoardHomeService.Home(List.of(), List.of());
        var box = HomeLayout.Cell.linksOfTheDay();
        set(HomeLayout.ROWS, "links\nrecent | links");
        assertThat(layout().placement()).as("no board of that code is read").isEqualTo(new HomeLayout.Placement(Map.of(), 10, 0));
        assertThat(layout().sections(home, false)).containsExactly(new HomeLayout.Section(true, List.of(List.of(box))),
                new HomeLayout.Section(false, List.of(List.of(HomeLayout.Cell.recent(List.of(), false)), List.of(box))));
        assertThat(layout().sections(home, true)).containsExactly(
                new HomeLayout.Section(false, List.of(List.of(HomeLayout.Cell.recent(List.of(), false)))));
        assertThat(layout().showsLinks()).isTrue();
        linksKept = false;
        assertThat(layout().sections(home, false)).as("nothing is summarised: no empty row").hasSize(1);
        assertThat(layout().showsLinks()).isFalse();
        linksKept = true;
        for (var none : List.of("", "recent2")) {
            set(HomeLayout.ROWS, none);
            assertThat(layout().showsLinks()).as(none).isFalse();
        }
        var checked = layout().siteSettings().getFirst();
        assertThat(checked.normalize("recent | links")).contains("recent | links");
        assertThat(checked.normalize("links 5")).as("it has no number of posts").isEmpty();
    }

    /** User decision 2026-12-27: {@code recent} and {@code popular} for a half box, {@code recent2} and {@code popular2} for a wide one. */
    @Test
    void onlyTheWideFormsOfTheListsShowTheAuthors() {
        set(HomeLayout.ROWS, "recent2\nrecent | popular\npopular2");
        var home = new BoardHomeService.Home(List.of(), List.of());
        assertThat(layout().sections(home, false)).containsExactly(
                new HomeLayout.Section(true, List.of(List.of(HomeLayout.Cell.recent(List.of(), true)))),
                new HomeLayout.Section(false, List.of(List.of(HomeLayout.Cell.recent(List.of(), false)), List.of(HomeLayout.Cell.popular(List.of(), false)))),
                new HomeLayout.Section(true, List.of(List.of(HomeLayout.Cell.popular(List.of(), true)))));
    }
}
