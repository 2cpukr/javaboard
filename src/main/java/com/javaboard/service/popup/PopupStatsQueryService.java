package com.javaboard.service.popup;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.popup.PopupDailyStat;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.popup.PopupStatsRow;
import com.javaboard.dto.popup.PopupStatsView;
import com.javaboard.repository.popup.DeletedPopupRepository;
import com.javaboard.repository.popup.PopupDailyStatRepository;
import com.javaboard.repository.popup.PopupRepository;
import com.javaboard.service.common.NameSearch;
import com.javaboard.service.common.Rates;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Daily popup statistics for the admin menu {@value #MENU}: impressions, link clicks and "다시 보지 않기" presses per
 * popup in a period (at most {@value #MAX_DAYS} days, default the last {@value #DEFAULT_DAYS}), and one popup's days.
 * Deleted popups follow the others when they have counts in the period (or are the chosen one). Days are dates
 * of the storage time zone; counts still in memory ({@link PopupCounter}) are not included yet.
 */
@Service
public class PopupStatsQueryService {

    public static final String MENU = "popup-stats";
    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;

    private final PopupDailyStatRepository stats;
    private final PopupRepository popups;
    private final DeletedPopupRepository deletedPopups;
    private final StorageTimeZone storageTimeZone;
    private final DisplayTime displayTime;

    public PopupStatsQueryService(PopupDailyStatRepository stats, PopupRepository popups,
                                  DeletedPopupRepository deletedPopups, StorageTimeZone storageTimeZone,
                                  DisplayTime displayTime) {
        this.stats = stats;
        this.popups = popups;
        this.deletedPopups = deletedPopups;
        this.storageTimeZone = storageTimeZone;
        this.displayTime = displayTime;
    }

    /**
     * {@code from}/{@code to} may be missing (last 30 days) or swapped; a longer period is cut to its last 366 days.
     * {@code query} (part of a popup's name) narrows the popups and the total.
     */
    @Transactional(readOnly = true)
    public PopupStatsView stats(LocalDate from, LocalDate to, Long popupId, String query) {
        var range = DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), DEFAULT_DAYS, MAX_DAYS);
        var start = range.from();
        var end = range.to();
        Map<Long, long[]> totals = new HashMap<>();
        for (var row : stats.totals(start, end)) {
            totals.put((Long) row[0], new long[]{((Number) row[1]).longValue(), ((Number) row[2]).longValue(),
                    ((Number) row[3]).longValue()});
        }
        var all = new ArrayList<PopupStatsRow>();
        var others = new HashSet<>(totals.keySet());
        if (popupId != null) {
            others.add(popupId);
        }
        for (var popup : popups.findLabelsInOrder()) {
            others.remove(popup.id());
            all.add(row(popup.id(), popup.name(), popup.type().label(), null,
                    totals.getOrDefault(popup.id(), new long[3])));
        }
        if (!others.isEmpty()) {
            for (var popup : deletedPopups.findByIdInOrderByDeletedAtDescIdDesc(others)) {
                all.add(row(popup.getId(), popup.getName(), popup.getType().label(),
                        displayTime.formatDate(popup.getDeletedAt()), totals.getOrDefault(popup.getId(), new long[3])));
            }
        }
        var text = NameSearch.text(query);
        var rows = all.stream().filter(row -> NameSearch.matches(row.label(), text)).toList();
        var total = row(null, "합계", null, null, rows.stream().mapToLong(PopupStatsRow::impressions).sum(),
                rows.stream().mapToLong(PopupStatsRow::clicks).sum(), rows.stream().mapToLong(PopupStatsRow::hides).sum());
        var selected = popupId == null ? null
                : rows.stream().filter(row -> row.popupId().equals(popupId)).findFirst().orElse(null);
        var daily = selected == null ? List.<PopupStatsRow>of() : daily(popupId, start, end);
        long max = daily.stream().mapToLong(PopupStatsRow::impressions).max().orElse(0);
        return new PopupStatsView(text, start, end, rows, total, selected == null ? null : selected.popupId(),
                selected == null ? null : selected.label(), daily, max);
    }

    /** Every day of the period, newest first, days without counts as zeros. */
    private List<PopupStatsRow> daily(Long popupId, LocalDate start, LocalDate end) {
        var byDay = stats.daily(popupId, start, end).stream()
                .collect(Collectors.toMap(PopupDailyStat::getStatDate, Function.identity()));
        var days = new ArrayList<PopupStatsRow>();
        for (var day = end; !day.isBefore(start); day = day.minusDays(1)) {
            var stat = byDay.get(day);
            days.add(stat == null ? row(popupId, day.toString(), null, null, 0, 0, 0)
                    : row(popupId, day.toString(), null, null, stat.getImpressions(), stat.getClicks(), stat.getHides()));
        }
        return days;
    }

    private static PopupStatsRow row(Long id, String label, String type, String deletedOn, long[] counts) {
        return row(id, label, type, deletedOn, counts[0], counts[1], counts[2]);
    }

    private static PopupStatsRow row(Long id, String label, String type, String deletedOn, long impressions,
                                     long clicks, long hides) {
        return new PopupStatsRow(id, label, type, deletedOn, impressions, clicks, hides, Rates.percent(clicks, impressions),
                Rates.percent(hides, impressions));
    }
}
