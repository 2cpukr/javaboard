package com.javaboard.service.board.home;

import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.banner.BannerHomePlaces;
import com.javaboard.dto.banner.BannerHomePlaces.Place;
import com.javaboard.dto.banner.BannerHomePlaces.Side;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.javaboard.domain.banner.BannerScreen.PC;
import static com.javaboard.domain.banner.BannerScreen.PHONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The places pressed for a banner group on the home page, written into home.rows. */
class HomeBannerPlacesTest {

    private static final List<BannerScreen> BOTH = List.of(PC, PHONE);

    private final SiteSettingRepository stored = mock(SiteSettingRepository.class);
    private final SiteSettingService settings = mock(SiteSettingService.class);
    private final BoardAccess access = mock(BoardAccess.class);
    /** The groups "ad" and "side" show in the home columns. */
    private final ColumnBanners banners = mock(ColumnBanners.class, call -> List.of("ad", "side").contains(call.getArgument(0)));
    /** Every board but "gone_board" is there. */
    private final BoardDirectory boards = mock(BoardDirectory.class, call -> "gone_board".equals(call.getArgument(0))
            ? Optional.empty() : Optional.of(mock(BoardEntry.class)));
    private final HomeBannerPlaces places = new HomeBannerPlaces(
            new HomeLayout(new SettingCache(stored, Duration.ZERO), banners, () -> true, boards), access, settings);

    private void set(String key, String value) {
        when(stored.findById(key)).thenReturn(Optional.of(new SiteSetting(key, value, "STRING", "")));
    }

    private static BoardMenu group(long id, String... codes) {
        return new BoardMenu(id, "그룹", Stream.of(codes)
                .map(code -> new BoardMenu.Item((long) code.hashCode(), code, code, !code.startsWith("own"))).toList());
    }

    /** What pressing there saves on the page as it is now. */
    private String saved(int row, Side side) {
        return saved(List.of(on(row, side, null)), List.of());
    }

    private static Place on(int row, Side side, BannerScreen screen) {
        return new Place(row, side, screen);
    }

    private String saved(List<Place> added, List<Place> removed) {
        places.change("ad", new BannerHomePlaces(places.layout(), added, removed));
        return saved();
    }

    private String saved() {
        var request = ArgumentCaptor.forClass(SiteSettingUpdateRequest.class);
        verify(settings).updateSetting(request.capture());
        assertThat(request.getValue().settingKey()).isEqualTo(HomeLayout.ROWS);
        return request.getValue().settingValue();
    }

    @Test
    void aWideBannerGoesBetweenTheRows() {
        set(HomeLayout.ROWS, "recent 5\nfree | qna\ngallery 8");
        assertThat(saved(1, Side.WIDE)).isEqualTo("recent 5\nbanner:ad\nfree | qna\ngallery 8");
    }

    /** A group keeps the places it has, and only those pressed again go. */
    @Test
    void severalPlacesAreAddedAndTakenOffAtOnce() {
        set(HomeLayout.ROWS, "banner:ad\nrecent\nfree | banner:ad\n| banner:ad\nqna |");
        assertThat(saved(List.of(on(5, Side.RIGHT, null), on(1, Side.WIDE, null), on(4, Side.LEFT, null)),
                List.of(on(0, Side.WIDE, null), on(2, Side.RIGHT, null), on(2, Side.LEFT, null))))
                .isEqualTo("banner:ad\nrecent\nfree |\n| banner:ad\nbanner:ad |\nqna |\n| banner:ad");
        assertThat(places.count("ad", PC)).as("as it is stored").isEqualTo(3);
        assertThat(places.count("side", PC)).isZero();
    }

    /** A place taken off computers stays on phones, and the other way round. */
    @Test
    void eachScreenHasItsOwnPlaces() {
        set(HomeLayout.ROWS, "recent\nbanner:ad\nfree | banner:ad\nbanner:side");
        assertThat(saved(List.of(on(4, Side.WIDE, PHONE), on(0, Side.LEFT, PC)),
                List.of(on(1, Side.WIDE, PC), on(2, Side.RIGHT, PHONE))))
                .isEqualTo("banner:ad:pc |\nrecent\nbanner:ad:phone\nfree | banner:ad:pc\nbanner:side\nbanner:ad:phone");
        set(HomeLayout.ROWS, "banner:ad:pc |\nrecent\nbanner:ad\nfree | banner:ad:phone\nbanner:ad:phone");
        assertThat(places.count("ad", PC)).isEqualTo(2);
        assertThat(places.count("ad", PHONE)).isEqualTo(3);
    }

    @Test
    void theSamePlaceOnBothScreensIsOneLine() {
        set(HomeLayout.ROWS, "recent\nbanner:ad:pc\n| banner:ad:phone\nqna");
        assertThat(saved(List.of(on(1, Side.WIDE, PHONE), on(3, Side.LEFT, PC), on(4, Side.RIGHT, PC), on(4, Side.RIGHT, PHONE)), List.of()))
                .as("beside each other, not a left and a right one").isEqualTo("recent\nbanner:ad\n| banner:ad:phone\nbanner:ad:pc |\nqna\n| banner:ad");
    }

    @Test
    void aGroupTakenOffOneScreenStaysOnTheOther() {
        set(HomeLayout.ROWS, "recent\nbanner:ad\nfree | banner:ad:pc\nbanner:ad:phone");
        places.remove("ad", List.of(PC));
        assertThat(saved()).isEqualTo("recent\nbanner:ad:phone\nfree |\nbanner:ad:phone");
    }

    @Test
    void aGroupTakenOffThePageLeavesTheOthersWhereTheyAre() {
        set(HomeLayout.ROWS, "recent\nbanner:ad\nfree | banner:ad\nbanner:side | banner:ad");
        places.remove("ad", BOTH);
        assertThat(saved()).isEqualTo("recent\nfree |\nbanner:side |");
    }

    @Test
    void aGroupThatIsNotOnThePageChangesNothing() {
        set(HomeLayout.ROWS, "recent\nbanner:side");
        places.remove("ad", BOTH);
        set(HomeLayout.ROWS, ""); // The default page is not written down for it either.
        places.remove("ad", BOTH);
        verify(settings, never()).updateSetting(any());
    }

    /** The setting refuses such a line, left there before groups took theirs along. */
    @Test
    void theLinesOfGroupsAndBoardsThatAreGoneAreNotSavedAgain() {
        set(HomeLayout.ROWS, "recent\nbanner:gone\nfree | banner:gone\ngone_board 5");
        assertThat(saved(4, Side.WIDE)).isEqualTo("recent\nfree |\nbanner:ad");
    }

    @Test
    void theDefaultPageBecomesRowsWithTheBoardsAGuestSeesFirst() {
        when(access.menu(null)).thenReturn(List.of(group(1, "free", "own_help", "market", "gallery"), group(2, "qna")));
        when(access.open()).thenReturn(List.of(group(1, "free", "staff", "own_help", "market", "gallery"), group(2, "qna")));
        assertThat(places.layout()).isEqualTo("recent2\nfree | market\ngallery |\nstaff |\nqna |");
    }

    /** Boards past the first twelve, a guest's or of all, are not on the default page. */
    @Test
    void theDefaultPageHoldsNoMoreBoardsThanItShows() {
        var codes = IntStream.range(0, 20).mapToObj(number -> "b" + number).toArray(String[]::new);
        when(access.open()).thenReturn(List.of(group(1, codes)));
        when(access.menu(null)).thenReturn(List.of(group(1, "b1", "b13")));
        assertThat(places.layout()).contains("b1 | b13").contains("b11").doesNotContain("b12").doesNotContain("b14");
    }

    @Test
    void aPageLaidOutAnewMeanwhileIsNotOverwritten() {
        set(HomeLayout.ROWS, "recent\nqna");
        for (var stale : List.of(new BannerHomePlaces("recent", List.of(on(0, Side.WIDE, null)), null),
                new BannerHomePlaces("recent\nqna", List.of(on(3, Side.WIDE, PC)), null))) {
            assertThatThrownBy(() -> places.change("ad", stale)).isInstanceOf(BusinessException.class)
                    .hasMessageContaining("그사이 첫 화면 배치가 바뀌었습니다");
        }
        verify(settings, never()).updateSetting(any());
    }
}
