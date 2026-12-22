package com.javaboard.service.board.home;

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

        var columns = new HomeLayout(new SettingCache(settings, Duration.ZERO)).columns(home);
        assertThat(columns.get(0)).containsExactly(HomeLayout.Cell.board(free), HomeLayout.Cell.recent(List.of()));
        assertThat(columns.get(1)).containsExactly(HomeLayout.Cell.board(qna));

        set(HomeLayout.LEFT, "");
        set(HomeLayout.RIGHT, null);
        assertThat(new HomeLayout(new SettingCache(settings, Duration.ZERO)).columns(home)).as("default home page").isNull();
    }

    @Test
    void thePlacementNamesTheBoardsToBuildAndWhetherTheNewestPostsShow() {
        set(HomeLayout.LEFT, "free\nqna");
        set(HomeLayout.RIGHT, "free");
        assertThat(new HomeLayout(new SettingCache(settings, Duration.ZERO)).placement())
                .isEqualTo(new HomeLayout.Placement(Map.of("free", 0, "qna", 0), 0, 0));

        set(HomeLayout.RIGHT, "recent");
        assertThat(new HomeLayout(new SettingCache(settings, Duration.ZERO)).placement().recent()).isEqualTo(10);

        set(HomeLayout.LEFT, "recent 20\nfree 7\nbanner:side");
        set(HomeLayout.RIGHT, "popular\nfree 10");
        assertThat(new HomeLayout(new SettingCache(settings, Duration.ZERO)).placement())
                .as("a board placed twice is built once, with the most posts")
                .isEqualTo(new HomeLayout.Placement(Map.of("free", 10), 20, 10));

        set(HomeLayout.LEFT, null);
        set(HomeLayout.RIGHT, "");
        assertThat(new HomeLayout(new SettingCache(settings, Duration.ZERO)).placement()).as("default home page").isNull();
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
        var layout = new HomeLayout(new SettingCache(settings, Duration.ZERO));
        var widgets = READABLE.get(0).boards().stream()
                .map(board -> new BoardHomeService.Widget(board, List.<ArticleRow>of(), "f", Map.of())).toList();
        var home = new BoardHomeService.Home(List.of(), List.of(new BoardHomeService.GroupWidgets("일반", widgets)));

        assertThat(layout.inPhoneOrder(layout.columns(home))).containsExactly(List.of(
                HomeLayout.Cell.recent(List.of()), HomeLayout.Cell.popular(List.of()), HomeLayout.Cell.banner("side"),
                HomeLayout.Cell.board(widgets.get(0)), HomeLayout.Cell.board(widgets.get(1))));
        assertThat(layout.inPhoneOrder(null)).as("default home page").isNull();
    }
}
