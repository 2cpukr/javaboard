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
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * "오늘의 링크" (docs/features/05-today-links.md): the links members put in posts, with what an AI told of them and the post
 * each is in, the newest post first. A visitor sees those of the boards open to everyone, a member also those of the
 * members' boards. All who may see the same boards see the same links, so a page is read once for them ({@link TodayLinkPages}) and the boxes on the site's pages cost no query of their own.
 */
@Service
public class TodayLinks {

    static final int ROWS = 20;
    /** As far as the pages go back; what is older has its day's page and is found by searching. */
    static final int MOST = ROWS * 50;
    static final int BOX = 3;

    private final BoardAccess access;
    private final LinkSummarySettings settings;
    private final TodayLinkPages pages;
    private final LinkDays days;
    private final SearchRuns runs;
    private final SearchCountLimit countLimit;
    private final WordFilter wordFilter;
    private final KeptValue<List<Long>> forVisitors;
    private final KeptValue<List<Long>> forMembers;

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
        this.forVisitors = new KeptValue<>(boardsKept);
        this.forMembers = new KeptValue<>(boardsKept);
    }

    /** The newest links for a box, at most {@value #BOX}, however old (user decision 2027-01-01); the same ones for everybody who may list the same boards. */
    public List<Item> box(Authentication viewer) {
        return pages.items(wanted(viewer, false), 0, BOX);
    }

    /** Page {@code page} (1-based; past the end shows the last page) of all links, or only those with a summary ({@code told}). */
    public TodayLinksView page(Authentication viewer, boolean told, int page) {
        return view(wanted(viewer, told), new LinkSearch(null, told), page, MOST);
    }

    /** The links of one day; empty when there are none, with a summary or not. */
    public Optional<OneDay> day(Authentication viewer, LocalDate date, boolean told, int page) {
        var all = wanted(viewer, told);
        var from = days.start(date);
        var until = days.start(date.plusDays(1));
        var links = view(all.within(from, until), new LinkSearch(null, told), page, MOST);
        if (links.empty() && (!told || pages.count(wanted(viewer, false).within(from, until), 1) == 0)) {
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
        var wanted = wanted(viewer, search.told()).searched(search.words(), wordFilter.words(WordFilterList.SEARCH_HIDDEN));
        int max = countLimit.max();
        return runs.run(List.of("today-links", wanted, page, max), viewer != null, Optional::empty, () -> view(wanted, search, page, max));
    }

    /** The days that have links, the newest first, for search engines. */
    List<LocalDate> daysWithLinks(int most) {
        return pages.times(wanted(null, false), most).stream().map(days::of).distinct().toList();
    }

    private TodayLinksView view(Wanted wanted, LinkSearch search, int page, int most) {
        // One more tells that there are more than may be looked through.
        int counted = pages.count(wanted, most + 1);
        int total = Math.min(counted, most);
        var navigation = PageNavigation.of(page, (total + ROWS - 1) / ROWS);
        int offset = (navigation.current() - 1) * ROWS;
        var links = total == 0 ? List.<Item>of() : pages.items(wanted, offset, Math.min(ROWS, total - offset));
        return new TodayLinksView(links, navigation, search, total, search.active() && counted > most ? most : 0);
    }

    private Day day(Instant time) {
        var date = days.of(time);
        return new Day(date, days.name(date));
    }

    private Wanted wanted(Authentication viewer, boolean told) {
        return Wanted.all(viewer == null ? forVisitors.get(this::readForVisitors) : forMember(viewer), told, settings.withoutSummary());
    }

    /** Also the boards only members read (user decision 2027-01-02), as far as this one may. */
    private List<Long> forMember(Authentication viewer) {
        var mine = listedAndRead(viewer);
        return forMembers.get(() -> access.openToMembers().stream().sorted().toList()).stream().filter(mine::contains).toList();
    }

    /** The boards every visitor may list and read, in a fixed order; search engines are told of no others. */
    private List<Long> readForVisitors() {
        return listedAndRead(null).stream().sorted().toList();
    }

    /** Without the boards that list one's own posts only. */
    private Set<Long> listedAndRead(Authentication viewer) {
        var listed = access.menu(viewer).stream().flatMap(group -> group.boards().stream()).map(BoardMenu.Item::id).collect(Collectors.toSet());
        return access.readable(viewer).stream().flatMap(group -> group.boards().stream()).filter(BoardMenu.Item::everyPost)
                .map(BoardMenu.Item::id).filter(listed::contains).collect(Collectors.toSet());
    }
}
