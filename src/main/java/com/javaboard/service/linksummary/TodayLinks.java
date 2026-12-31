package com.javaboard.service.linksummary;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.linksummary.LinkSearch;
import com.javaboard.dto.linksummary.TodayLinksView;
import com.javaboard.dto.linksummary.TodayLinksView.Day;
import com.javaboard.dto.linksummary.TodayLinksView.Item;
import com.javaboard.dto.linksummary.TodayLinksView.OneDay;
import com.javaboard.repository.link.ListedLinks.Wanted;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.common.KeptValue;
import com.javaboard.service.searchlimit.SearchCountLimit;
import com.javaboard.service.searchlimit.SearchRuns;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * "오늘의 링크" (docs/features/05-today-links.md): the links members put in posts every visitor may read, with what an AI told of them and the post
 * each is in, by the day they were posted. Everybody sees the same of them, less the boards they may not list, so a page is
 * read once for all ({@link TodayLinkPages}) and the boxes on the site's pages cost no query of their own.
 */
@Service
public class TodayLinks {

    static final int ROWS = 20;
    /** As far as the pages go back; what is older has its day's page and is found by searching. */
    static final int MOST = ROWS * 50;
    static final int BOX = 3;
    /** The box shows the links of this many days, today's included (user decision 2027-01-01); without any it is not there. */
    static final int BOX_DAYS = 3;

    private final BoardAccess access;
    private final LinkSummarySettings settings;
    private final TodayLinkPages pages;
    private final LinkDays days;
    private final SearchRuns runs;
    private final SearchCountLimit countLimit;
    private final WordFilter wordFilter;
    private final KeptValue<List<Long>> open;

    TodayLinks(BoardAccess access, LinkSummarySettings settings, TodayLinkPages pages, LinkDays days, SearchRuns runs,
               SearchCountLimit countLimit, WordFilter wordFilter,
               @Value("${javaboard.today-links.boards-kept:10s}") Duration boardsKept) {
        this.access = access;
        this.settings = settings;
        this.pages = pages;
        this.days = days;
        this.runs = runs;
        this.countLimit = countLimit;
        this.wordFilter = wordFilter;
        this.open = new KeptValue<>(boardsKept);
    }

    /** The newest links for a box, at most {@value #BOX}; the same ones for everybody who may list the same boards. */
    public List<Item> box(Authentication viewer) {
        return pages.items(wanted(viewer).within(days.start(days.today().minusDays(BOX_DAYS - 1L)), null), 0, BOX);
    }

    /** Page {@code page} (1-based; past the end shows the last page) of all links. */
    public TodayLinksView page(Authentication viewer, int page) {
        return view(wanted(viewer), LinkSearch.NONE, page, MOST);
    }

    /** The links of one day; empty when there are none. */
    public Optional<OneDay> day(Authentication viewer, LocalDate date, int page) {
        var all = wanted(viewer);
        var from = days.start(date);
        var until = days.start(date.plusDays(1));
        var links = view(all.within(from, until), LinkSearch.NONE, page, MOST);
        if (links.empty()) {
            return Optional.empty();
        }
        return Optional.of(new OneDay(date, days.fullName(date), links, pages.last(all.within(null, from)).map(this::day).orElse(null),
                pages.first(all.within(until, null)).map(this::day).orElse(null)));
    }

    /**
     * The links with these words, by the rules of the site's other searches: how many run at once ({@link SearchRuns}), how many
     * results may be looked through ({@link SearchCountLimit#max}) and the words never found.
     *
     * @throws com.javaboard.exception.SearchBusyException too many searches run at once
     */
    public TodayLinksView search(Authentication viewer, LinkSearch search, int page) {
        var wanted = wanted(viewer).searched(search.words(), wordFilter.words(WordFilterList.SEARCH_HIDDEN));
        int max = countLimit.max();
        return runs.run(List.of("today-links", wanted, page, max), viewer != null, Optional::empty, () -> view(wanted, search, page, max));
    }

    /** The days that have links, the newest first, for search engines. */
    List<LocalDate> daysWithLinks(int most) {
        return pages.times(wanted(null), most).stream().map(days::of).distinct().toList();
    }

    private TodayLinksView view(Wanted wanted, LinkSearch search, int page, int most) {
        // One more tells that there are more than may be looked through.
        int counted = pages.count(wanted, most + 1);
        int total = Math.min(counted, most);
        var navigation = PageNavigation.of(page, (total + ROWS - 1) / ROWS);
        int offset = (navigation.current() - 1) * ROWS;
        var links = total == 0 ? List.<Item>of() : pages.items(wanted, offset, Math.min(ROWS, total - offset));
        return new TodayLinksView(byDay(links), navigation, search, total, search.active() && counted > most ? most : 0);
    }

    private List<Day> byDay(List<Item> links) {
        return links.stream().collect(Collectors.groupingBy(link -> days.of(link.postedAt()), LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream().map(day -> new Day(day.getKey(), days.name(day.getKey()), day.getValue())).toList();
    }

    private Day day(Instant time) {
        var date = days.of(time);
        return new Day(date, days.name(date), List.of());
    }

    private Wanted wanted(Authentication viewer) {
        var open = this.open.get(this::readOpen);
        if (viewer != null) {
            var listed = access.menu(viewer).stream().flatMap(group -> group.boards().stream()).map(BoardMenu.Item::id).collect(Collectors.toSet());
            open = open.stream().filter(listed::contains).toList();
        }
        // Of a post on X, only whose it is may be told: a summary from before that decision is not shown here either.
        return Wanted.all(open, settings.withoutSummary());
    }

    /** The boards every visitor may list and read, in a fixed order. */
    private List<Long> readOpen() {
        var listed = access.menu(null).stream().flatMap(group -> group.boards().stream()).map(BoardMenu.Item::id).collect(Collectors.toSet());
        return access.readable(null).stream().flatMap(group -> group.boards().stream()).filter(BoardMenu.Item::everyPost)
                .map(BoardMenu.Item::id).filter(listed::contains).sorted().toList();
    }
}
