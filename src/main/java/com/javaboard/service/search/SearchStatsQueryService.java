package com.javaboard.service.search;

import com.javaboard.service.partition.LogRetention;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.search.SearchStatsView;
import com.javaboard.repository.search.DailySearchStatRepository;
import com.javaboard.repository.search.SearchLogRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/** Reads the board search statistics for the admin screen. */
@Service
public class SearchStatsQueryService {

    public static final String MENU = "search-stats";
    static final int DEFAULT_DAYS = 7;
    static final int MAX_DAYS = 366;
    static final int TOP = 50;
    static final int RECENT = 50;
    static final int WITHOUT_RESULTS = 20;
    private static final String DELETED_BOARD = "(삭제된 게시판)";
    private static final String SITE_SEARCH = "사이트 전체";

    private final DailySearchStatRepository stats;
    private final SearchLogRepository logs;
    private final BoardDirectory boards;
    private final LogRetention retention;
    private final StorageTimeZone storageTimeZone;
    private final DisplayTime displayTime;

    public SearchStatsQueryService(DailySearchStatRepository stats, SearchLogRepository logs, BoardDirectory boards,
                                   LogRetention retention, StorageTimeZone storageTimeZone, DisplayTime displayTime) {
        this.stats = stats;
        this.logs = logs;
        this.boards = boards;
        this.retention = retention;
        this.storageTimeZone = storageTimeZone;
        this.displayTime = displayTime;
    }

    /** {@code from}/{@code to} as {@link DateRange#of} (last 7 days by default); {@code boardId} null for all boards. */
    @Transactional(readOnly = true)
    public SearchStatsView stats(LocalDate from, LocalDate to, Long boardId) {
        var zone = storageTimeZone.zone();
        var range = DateRange.of(from, to, LocalDate.now(zone), DEFAULT_DAYS, MAX_DAYS);
        var choices = new ArrayList<SearchStatsView.Board>();
        choices.add(new SearchStatsView.Board(BoardSearchLogs.SITE_BOARD_ID, SITE_SEARCH, "검색"));
        boards.all().forEach(board -> choices.add(new SearchStatsView.Board(board.id(), board.name(), board.groupName())));
        Map<Long, String> names = choices.stream()
                .collect(Collectors.toMap(SearchStatsView.Board::id, SearchStatsView.Board::name));

        var popular = new ArrayList<SearchStatsView.Keyword>();
        for (var row : stats.popular(range.from(), range.to(), boardId, PageRequest.of(0, TOP))) {
            popular.add(new SearchStatsView.Keyword(popular.size() + 1, (String) row[0], ((Number) row[1]).longValue()));
        }
        var start = range.from().atStartOfDay(zone).toInstant();
        var end = range.to().plusDays(1).atStartOfDay(zone).toInstant();
        Map<String, String> fieldLabels = new HashMap<>(ArticleSearch.NONE.fields().stream()
                .collect(Collectors.toMap(Enum::name, ArticleSearch.Field::label)));
        fieldLabels.put(BoardSearchLogs.SITE_FIELD, SITE_SEARCH);
        var recent = logs.recent(start, end, boardId, PageRequest.of(0, RECENT)).stream()
                .map(search -> new SearchStatsView.Search(displayTime.format(search.getCreatedAt()),
                        names.getOrDefault(search.getBoardId(), DELETED_BOARD),
                        fieldLabels.getOrDefault(search.getSearchField(), search.getSearchField()), search.getKeyword(),
                        search.isMember(), search.getResultCount()))
                .toList();
        var withoutResults = new ArrayList<SearchStatsView.Missing>();
        for (var row : logs.withoutResults(start, end, boardId, PageRequest.of(0, WITHOUT_RESULTS))) {
            withoutResults.add(new SearchStatsView.Missing(withoutResults.size() + 1, (String) row[0],
                    ((Number) row[1]).longValue()));
        }
        return new SearchStatsView(range.from(), range.to(), boardId, choices, logs.countBetween(start, end, boardId),
                popular, popular.stream().mapToLong(SearchStatsView.Keyword::people).max().orElse(0), withoutResults, recent,
                retention.months(LogRetention.SEARCH_KEY));
    }
}
