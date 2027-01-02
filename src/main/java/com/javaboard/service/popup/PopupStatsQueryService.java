package com.javaboard.service.popup;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.ItemStatsView;
import com.javaboard.dto.popup.PopupStatsRow;
import com.javaboard.dto.popup.PopupStatsView;
import com.javaboard.repository.popup.PopupDailyStatRepository;
import com.javaboard.repository.popup.PopupRepository;
import com.javaboard.service.common.ItemStats;
import com.javaboard.service.common.NameSearch;
import com.javaboard.service.common.Rates;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;

/**
 * Popup statistics for the admin menu {@value #MENU}: impressions, link clicks and "다시 보지 않기" presses of every popup
 * in a period (at most {@link ItemStats#MAX_DAYS} days, default the last {@link ItemStats#DEFAULT_DAYS}), or of one popup by
 * day. Days are dates of the storage time zone;
 * counts still in memory ({@link PopupCounter}) are not included yet.
 */
@Service
public class PopupStatsQueryService {

    public static final String MENU = "popup-stats";

    private final PopupDailyStatRepository stats;
    private final PopupRepository popups;
    private final ItemStats itemStats;
    private final StorageTimeZone storageTimeZone;

    public PopupStatsQueryService(PopupDailyStatRepository stats, PopupRepository popups,
                                  ItemStats itemStats, StorageTimeZone storageTimeZone) {
        this.stats = stats;
        this.popups = popups;
        this.itemStats = itemStats;
        this.storageTimeZone = storageTimeZone;
    }

    /**
     * {@code from}/{@code to} may be missing (last 30 days) or swapped; a longer period is cut to its last 366 days.
     * {@code query} (part of a popup's name) narrows the popups and the total.
     */
    @Transactional(readOnly = true)
    public PopupStatsView stats(LocalDate from, LocalDate to, String query) {
        var range = DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), ItemStats.DEFAULT_DAYS, ItemStats.MAX_DAYS);
        var start = range.from();
        var end = range.to();
        Map<Long, long[]> totals = new HashMap<>();
        for (var row : stats.totals(start, end)) {
            totals.put((Long) row[0], new long[]{((Number) row[1]).longValue(), ((Number) row[2]).longValue(),
                    ((Number) row[3]).longValue()});
        }
        var all = new ArrayList<PopupStatsRow>();
        for (var popup : popups.findLabelsInOrder()) {
            all.add(row(popup.id(), popup.name(), popup.type().label(),
                    totals.getOrDefault(popup.id(), new long[3])));
        }
        var text = NameSearch.text(query);
        var rows = all.stream().filter(row -> NameSearch.matches(row.label(), text)).toList();
        var total = row(null, "합계", null, rows.stream().mapToLong(PopupStatsRow::impressions).sum(),
                rows.stream().mapToLong(PopupStatsRow::clicks).sum(), rows.stream().mapToLong(PopupStatsRow::hides).sum());
        return new PopupStatsView(text, start, end, rows, total);
    }

    /** One popup by day: the days asked for, or all it has been shown; empty when there never was such a popup. */
    @Transactional(readOnly = true)
    public Optional<ItemStatsView> one(Long id, LocalDate from, LocalDate to) {
        return popups.findById(id)
                .map(popup -> new ItemStats.Item(id, popup.getName(), null, PopupImageStore.url(popup.getBackgroundImage()),
                        popup.getPlacement().label(), List.of(), popup.getCreatedAt(), popup.getStartsAt(), popup.getEndsAt()))
                .map(item -> itemStats.view(item, from, to, null, stats.countedDays(id), (start, end) -> stats.daily(id, start, end)
                        .stream().map(day -> new ItemStats.Counts(day.getStatDate(), null, day.getImpressions(), day.getClicks(), day.getHides()))
                        .toList()));
    }

    private static PopupStatsRow row(Long id, String label, String type, long[] counts) {
        return row(id, label, type, counts[0], counts[1], counts[2]);
    }

    private static PopupStatsRow row(Long id, String label, String type, long impressions,
                                     long clicks, long hides) {
        return new PopupStatsRow(id, label, type, impressions, clicks, hides, Rates.percent(clicks, impressions));
    }
}
