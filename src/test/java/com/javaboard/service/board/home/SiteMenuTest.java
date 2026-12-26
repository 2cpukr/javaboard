package com.javaboard.service.board.home;

import com.javaboard.service.banner.SiteBanners;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The menu bar (site.menu) and the home columns (home.left, home.right) the administrator arranges. */
class SiteMenuTest {

    private static final List<BoardMenu> READABLE = List.of(new BoardMenu(1L, "일반", List.of(
            new BoardMenu.Item(1L, "free", "자유게시판", true), new BoardMenu.Item(2L, "qna", "QnA", true))));

    private final SiteSettingRepository settings = mock(SiteSettingRepository.class);

    /** The layout with only the banner group "side" having something to show. */
    private HomeLayout layout() {
        var banners = mock(SiteBanners.class);
        when(banners.takesRoomInColumn("side")).thenReturn(true);
        return new HomeLayout(new SettingCache(settings, Duration.ZERO), banners);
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
    void homeColumnsPlaceTheNewestPostsAndTheWidgetsInOrder() {
        set(HomeLayout.LEFT, "free\nrecent");
        set(HomeLayout.RIGHT, "qna\nnone");
        var free = new BoardHomeService.Widget(READABLE.get(0).boards().get(0), List.<ArticleRow>of(), "f", Map.of());
        var qna = new BoardHomeService.Widget(READABLE.get(0).boards().get(1), List.<ArticleRow>of(), "f", Map.of());
        var home = new BoardHomeService.Home(List.of(), List.of(new BoardHomeService.GroupWidgets("일반", List.of(free, qna))));

        var columns = layout().sections(home, false).getFirst().columns();
        assertThat(columns.get(0)).containsExactly(HomeLayout.Cell.board(free), HomeLayout.Cell.recent(List.of()));
        assertThat(columns.get(1)).containsExactly(HomeLayout.Cell.board(qna));

        set(HomeLayout.LEFT, "");
        set(HomeLayout.RIGHT, null);
        assertThat(layout().sections(home, false)).as("default home page").isNull();
    }

    @Test
    void thePlacementNamesTheBoardsToBuildAndWhetherTheNewestPostsShow() {
        set(HomeLayout.LEFT, "free\nqna");
        set(HomeLayout.RIGHT, "free");
        assertThat(layout().placement())
                .isEqualTo(new HomeLayout.Placement(Map.of("free", 0, "qna", 0), 0, 0));

        set(HomeLayout.RIGHT, "recent");
        assertThat(layout().placement().recent()).isEqualTo(10);

        set(HomeLayout.LEFT, "recent 20\nfree 7\nbanner:side");
        set(HomeLayout.RIGHT, "popular\nfree 10");
        assertThat(layout().placement())
                .as("a board placed twice is built once, with the most posts")
                .isEqualTo(new HomeLayout.Placement(Map.of("free", 10), 20, 10));

        set(HomeLayout.LEFT, null);
        set(HomeLayout.RIGHT, "");
        assertThat(layout().placement()).as("default home page").isNull();
    }

    @Test
    void homeColumnLinesTakeANumberOfPostsOrABannerGroup() {
        assertThat(HomeLine.checked("recent  20\n free 10 \n\nbanner: Side\npopular"))
                .contains("recent 20\nfree 10\nbanner:side\npopular");
        assertThat(HomeLine.checked("")).contains("");
        for (var refused : List.of("recent 0", "recent 31", "recent 100", "recent many", "free 1 2", "자유 10", "banner:",
                "banner:a b", "banner:side 3", "banner:<b>")) {
            assertThat(HomeLine.checked("free\n" + refused)).as(refused).isEmpty();
        }
    }

    @Test
    void aPhoneShowsTheListsThenTheBannersThenTheBoardsRowByRow() {
        set(HomeLayout.LEFT, "free\nbanner:side\nrecent");
        set(HomeLayout.RIGHT, "qna\npopular");
        var layout = layout();
        var widgets = READABLE.get(0).boards().stream()
                .map(board -> new BoardHomeService.Widget(board, List.<ArticleRow>of(), "f", Map.of())).toList();
        var home = new BoardHomeService.Home(List.of(), List.of(new BoardHomeService.GroupWidgets("일반", widgets)));

        assertThat(layout.sections(home, true).getFirst().columns()).containsExactly(List.of(
                HomeLayout.Cell.recent(List.of()), HomeLayout.Cell.popular(List.of()), HomeLayout.Cell.banner("side"),
                HomeLayout.Cell.board(widgets.get(0)), HomeLayout.Cell.board(widgets.get(1))));
    }

    @Test
    void homeRowsAreAWideBoxOrTwoHalves() {
        assertThat(HomeRow.checked("recent  5\nfree|qna 7\n\n gallery 8\nfree |\n| banner: Side"))
                .contains("recent 5\nfree | qna 7\ngallery 8\nfree |\n| banner:side");
        assertThat(HomeRow.checked("")).contains("");
        for (var refused : List.of("|", "free | qna | recent", "free | 자유", "free qna", "recent 31")) {
            assertThat(HomeRow.checked("free\n" + refused)).as(refused).isEmpty();
        }
    }

    @Test
    void homeRowsShowInOrderInPlaceOfTheColumnsAndHalvesUnderHalvesShareTheirColumns() {
        set(HomeLayout.LEFT, "popular");
        set(HomeLayout.ROWS, "recent 5\nfree | qna\nnone |\nbanner:side | popular 3\nnone\nbanner:over\nfree 8");
        var layout = layout();
        var widgets = READABLE.get(0).boards().stream()
                .map(board -> new BoardHomeService.Widget(board, List.<ArticleRow>of(), "f", Map.of())).toList();
        var home = new BoardHomeService.Home(List.of(), List.of(new BoardHomeService.GroupWidgets("일반", widgets)));
        var free = HomeLayout.Cell.board(widgets.get(0));
        var qna = HomeLayout.Cell.board(widgets.get(1));
        var recent = new HomeLayout.Section(true, List.of(List.of(HomeLayout.Cell.recent(List.of()))));
        var last = new HomeLayout.Section(true, List.of(List.of(free)));
        var side = HomeLayout.Cell.banner("side");
        var popular = HomeLayout.Cell.popular(List.of());

        assertThat(layout.placement()).isEqualTo(new HomeLayout.Placement(Map.of("free", 8, "qna", 0, "none", 0), 5, 3));
        assertThat(layout.sections(home, false)).as("a board the visitor may not see or a group with no banner now leaves no row").containsExactly(recent,
                new HomeLayout.Section(false, List.of(List.of(free, side), List.of(qna, popular))), last);
        assertThat(layout.sections(home, true)).as("a phone: as written, left first").containsExactly(recent,
                new HomeLayout.Section(false, List.of(List.of(free, qna, side, popular))), last);
    }
}
