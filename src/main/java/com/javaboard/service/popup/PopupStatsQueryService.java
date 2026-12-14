package com.javaboard.service.popup;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.popup.PopupDailyStat;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.popup.PopupStatsRow;
import com.javaboard.dto.popup.PopupStatsView;
import com.javaboard.repository.popup.PopupDailyStatRepository;
import com.javaboard.repository.popup.PopupLabel;
import com.javaboard.repository.popup.PopupRepository;
import com.javaboard.service.common.Rates;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Daily popup statistics for the admin menu {@value #MENU}: impressions, link clicks and "다시 보지 않기" presses per
 * popup in a period (at most {@value #MAX_DAYS} days, default the last {@value #DEFAULT_DAYS}), and one popup's days.
 * Days are dates of the storage time zone; counts still in memory ({@link PopupCounter}) are not included yet.
 */
@Service
public class PopupStatsQueryService {

    public static final String MENU = "popup-stats";
    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;

    private final PopupDailyStatRepository stats;
    private final PopupRepository popups;
    private final StorageTimeZone storageTimeZone;

    public PopupStatsQueryService(PopupDailyStatRepository stats, PopupRepository popups,
                                  StorageTimeZone storageTimeZone) {
        this.stats = stats;
        this.popups = popups;
        this.storageTimeZone = storageTimeZone;
    }

    /** {@code from}/{@code to} may be missing (last 30 days) or swapped; a longer period is cut to its last 366 days. */
    @Transactional(readOnly = true)
    public PopupStatsView stats(LocalDate from, LocalDate to, Long popupId) {
        var range = DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), DEFAULT_DAYS, MAX_DAYS);
        var start = range.from();
        var end = range.to();
        Map<Long, long[]> totals = new HashMap<>();
        for (var row : stats.totals(start, end)) {
            totals.put((Long) row[0], new long[]{((Number) row[1]).longValue(), ((Number) row[2]).longValue(),
                    ((Number) row[3]).longValue()});
        }
        var all = popups.findLabelsInOrder();
        var rows = all.stream().map(popup -> {
            var counts = totals.getOrDefault(popup.id(), new long[3]);
            return row(popup.id(), popup.name(), popup.type().label(), counts[0], counts[1], counts[2]);
        }).toList();
        var total = row(null, "합계", null, rows.stream().mapToLong(PopupStatsRow::impressions).sum(),
                rows.stream().mapToLong(PopupStatsRow::clicks).sum(), rows.stream().mapToLong(PopupStatsRow::hides).sum());
        var selected = popupId == null ? null
                : all.stream().filter(popup -> popup.id().equals(popupId)).findFirst().orElse(null);
        var daily = selected == null ? List.<PopupStatsRow>of() : daily(selected, start, end);
        long max = daily.stream().mapToLong(PopupStatsRow::impressions).max().orElse(0);
        return new PopupStatsView(start, end, rows, total, selected == null ? null : selected.id(),
                selected == null ? null : selected.name(), daily, max);
    }

    /** Every day of the period, newest first, days without counts as zeros. */
    private List<PopupStatsRow> daily(PopupLabel popup, LocalDate start, LocalDate end) {
        var byDay = stats.daily(popup.id(), start, end).stream()
                .collect(Collectors.toMap(PopupDailyStat::getStatDate, Function.identity()));
        var days = new ArrayList<PopupStatsRow>();
        for (var day = end; !day.isBefore(start); day = day.minusDays(1)) {
            var stat = byDay.get(day);
            days.add(stat == null ? row(popup.id(), day.toString(), null, 0, 0, 0)
                    : row(popup.id(), day.toString(), null, stat.getImpressions(), stat.getClicks(), stat.getHides()));
        }
        return days;
    }

    private static PopupStatsRow row(Long id, String label, String type, long impressions, long clicks, long hides) {
        return new PopupStatsRow(id, label, type, impressions, clicks, hides, Rates.percent(clicks, impressions),
                Rates.percent(hides, impressions));
    }
}
