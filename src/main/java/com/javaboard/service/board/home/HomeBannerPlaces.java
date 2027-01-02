package com.javaboard.service.board.home;

import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.dto.banner.BannerHomePlaces;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The places on the home page an administrator presses for a banner group (admin/banner-groups): written into the site
 * setting {@link HomeLayout#ROWS}. The default home page is written there first as it shows now.
 */
@Service
public class HomeBannerPlaces {

    private final HomeLayout layout;
    private final BoardAccess access;
    private final SiteSettingService settings;

    public HomeBannerPlaces(HomeLayout layout, BoardAccess access, SiteSettingService settings) {
        this.layout = layout;
        this.access = access;
        this.settings = settings;
    }

    /** The home page as it is laid out now, in the form of {@link HomeLayout#ROWS}. */
    @Transactional(readOnly = true)
    public String layout() {
        return HomeRow.text(rows());
    }

    /**
     * Puts the banner group in the places added and takes it off those removed, in the caller's transaction (audited as
     * a change of the setting). 409 when the page was laid out anew since the administrator looked at it.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void change(String group, BannerHomePlaces places) {
        var rows = rows();
        if (!HomeRow.text(rows).equals(places.layout()) || places.added().stream().anyMatch(place -> place.row() > rows.size())) {
            throw new BusinessException(HttpStatus.CONFLICT, "homePlace",
                    "그사이 첫 화면 배치가 바뀌었습니다. 화면을 새로 고친 뒤 자리를 다시 고르세요.");
        }
        save(HomeRow.changed(rows, group, places.added(), places.removed()));
    }

    /**
     * Takes the banner group off the home page on these screens, in the caller's transaction, when it is deleted or no
     * longer shows there: its line would wait there for a group made later with the same code.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void remove(String group, Collection<BannerScreen> screens) {
        var rows = layout.rows();
        var others = rows;
        for (var screen : screens) {
            others = HomeRow.without(others, group, screen);
        }
        if (!others.equals(rows)) {
            save(others);
        }
    }

    /** Without the lines of groups and boards that are gone, which the setting refuses. */
    private void save(List<HomeRow> rows) {
        settings.updateSetting(new SiteSettingUpdateRequest(HomeLayout.ROWS,
                HomeRow.text(HomeRow.keeping(rows, layout::known))));
    }

    /** In how many places of the home page the banner group is on {@code screen}. */
    public int count(String group, BannerScreen screen) {
        return (int) layout.rows().stream().flatMap(HomeRow::boxes).filter(line -> line.banner(group) && line.on(screen)).count();
    }

    private List<HomeRow> rows() {
        var placed = layout.rows();
        return placed.isEmpty() ? defaultPage() : placed;
    }

    /**
     * The default home page ({@link BoardHomeService}): the newest posts, then each board group's boards two by two.
     * Every viewer has the first boards of their own menu there, so it holds a guest's and the first of all: a board
     * shows only to who may list it. A guest's boards come first in their group, in the rows the guest sees.
     */
    private List<HomeRow> defaultPage() {
        var guests = first(access.menu(null));
        var written = new LinkedHashSet<>(guests);
        written.addAll(first(access.open()));
        var rows = new ArrayList<HomeRow>();
        rows.add(new HomeRow(true, List.of(new HomeLine(HomeLayout.RECENT_WIDE, 0)), List.of()));
        for (var group : access.open()) {
            // A board that lists only one's own posts has no box on the home page.
            var boards = group.boards().stream().filter(BoardMenu.Item::everyPost).map(BoardMenu.Item::code)
                    .filter(written::contains).collect(Collectors.partitioningBy(guests::contains));
            addTwoByTwo(rows, boards.get(true));
            addTwoByTwo(rows, boards.get(false));
        }
        return rows;
    }

    private static LinkedHashSet<String> first(List<BoardMenu> menu) {
        return menu.stream().flatMap(group -> group.boards().stream()).limit(BoardHomeService.WIDGETS)
                .map(BoardMenu.Item::code).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static void addTwoByTwo(List<HomeRow> rows, List<String> boards) {
        for (int at = 0; at < boards.size(); at += 2) {
            rows.add(HomeRow.halves(board(boards.get(at)), at + 1 < boards.size() ? board(boards.get(at + 1)) : null));
        }
    }

    private static HomeLine board(String code) {
        return new HomeLine(code, 0);
    }
}
