package com.javaboard.service.banner;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.banner.BannerDailyStat;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.banner.BannerStatsRow;
import com.javaboard.dto.banner.BannerStatsView;
import com.javaboard.repository.banner.BannerDailyStatRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.repository.banner.DeletedBannerRepository;
import com.javaboard.service.common.NameSearch;
import com.javaboard.service.common.Rates;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Daily banner statistics for the admin menu {@value #MENU}: impressions, clicks and click-through rate per banner in a
 * period (at most {@value #MAX_DAYS} days, default the last {@value #DEFAULT_DAYS}), and one banner's days. Deleted
 * banners follow the others when they have counts in the period (or are the chosen one). Counts stay with the group a banner
 * was in that day: one moved to another group has a row for each. Days are dates of the storage
 * time zone; counts still in memory ({@link BannerCounter}) are not included yet.
 */
@Service
public class BannerStatsQueryService {

    public static final String MENU = "banner-stats";
    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;

    private final BannerDailyStatRepository stats;
    private final BannerRepository banners;
    private final DeletedBannerRepository deletedBanners;
    private final StorageTimeZone storageTimeZone;
    private final DisplayTime displayTime;

    public BannerStatsQueryService(BannerDailyStatRepository stats, BannerRepository banners,
                                   DeletedBannerRepository deletedBanners, StorageTimeZone storageTimeZone,
                                   DisplayTime displayTime) {
        this.stats = stats;
        this.banners = banners;
        this.deletedBanners = deletedBanners;
        this.storageTimeZone = storageTimeZone;
        this.displayTime = displayTime;
    }

    /**
     * {@code from}/{@code to} may be missing (last 30 days) or swapped; a longer period is cut to its last 366 days.
     * {@code group} (a group's name) and {@code query} (part of a banner's name) narrow the banners and the total.
     */
    @Transactional(readOnly = true)
    public BannerStatsView stats(LocalDate from, LocalDate to, Long bannerId, String group, String query) {
        var range = DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), DEFAULT_DAYS, MAX_DAYS);
        var start = range.from();
        var end = range.to();
        Map<Long, Map<String, long[]>> totals = new HashMap<>(); // By banner, then the group it was in.
        for (var row : stats.totals(start, end)) {
            totals.computeIfAbsent((Long) row[0], id -> new LinkedHashMap<>())
                    .merge((String) row[1], new long[]{((Number) row[3]).longValue(), ((Number) row[4]).longValue()},
                            (one, other) -> new long[]{one[0] + other[0], one[1] + other[1]});
        }
        var all = new ArrayList<BannerStatsRow>();
        var others = new HashSet<>(totals.keySet());
        if (bannerId != null) {
            others.add(bannerId);
        }
        for (var banner : banners.findAllInOrder()) {
            others.remove(banner.getId());
            addRows(all, banner.getId(), banner.getName(), banner.getGroup().getName(), banner.getType().label(), null, totals);
        }
        if (!others.isEmpty()) {
            for (var banner : deletedBanners.findByIdInOrderByDeletedAtDescIdDesc(others)) {
                addRows(all, banner.getId(), banner.getName(), banner.getGroupName(), banner.getType().label(),
                        displayTime.formatDate(banner.getDeletedAt()), totals);
            }
        }
        var groups = all.stream().map(BannerStatsRow::groupName).distinct().toList();
        var chosenGroup = NameSearch.text(group);
        var text = NameSearch.text(query);
        var rows = all.stream().filter(row -> chosenGroup == null || chosenGroup.equals(row.groupName()))
                .filter(row -> NameSearch.matches(row.label(), text)).toList();
        var total = row(null, "합계", null, false, null, null, rows.stream().mapToLong(BannerStatsRow::impressions).sum(),
                rows.stream().mapToLong(BannerStatsRow::clicks).sum());
        var selected = bannerId == null ? null
                : rows.stream().filter(row -> row.bannerId().equals(bannerId)).findFirst().orElse(null);
        var daily = selected == null ? List.<BannerStatsRow>of()
                : daily(bannerId, start, end, stat -> chosenGroup == null || chosenGroup.equals(Objects.requireNonNullElse(stat.getGroupName(), chosenGroup)));
        long max = daily.stream().mapToLong(BannerStatsRow::impressions).max().orElse(0);
        return new BannerStatsView(groups, chosenGroup, text, start, end, rows, total, selected == null ? null : selected.bannerId(),
                selected == null ? null : selected.label(), daily, max);
    }

    /** The banner's row in the group it is in (or was when deleted), then those in groups it was moved from. */
    private static void addRows(List<BannerStatsRow> all, Long id, String name, String group, String type, String deletedOn,
                                Map<Long, Map<String, long[]>> totals) {
        var byGroup = totals.getOrDefault(id, Collections.emptyMap()); // Not Map.of(): asked for null below.
        var now = byGroup.getOrDefault(group, new long[2]).clone();
        var untold = byGroup.getOrDefault(null, new long[2]);
        now[0] += untold[0];
        now[1] += untold[1];
        all.add(row(id, name, group, false, type, deletedOn, now[0], now[1]));
        byGroup.forEach((before, counts) -> {
            if (before != null && !before.equals(group)) {
                all.add(row(id, name, before, true, type, deletedOn, counts[0], counts[1]));
            }
        });
    }

    /** Every day of the period, newest first, days without counts (or of those not {@code asked} for) as zeros. */
    private List<BannerStatsRow> daily(Long bannerId, LocalDate start, LocalDate end, Predicate<BannerDailyStat> asked) {
        var byDay = stats.daily(bannerId, start, end).stream().filter(asked)
                .collect(Collectors.toMap(BannerDailyStat::getStatDate, stat -> new long[]{stat.getImpressions(), stat.getClicks()},
                        (one, other) -> new long[]{one[0] + other[0], one[1] + other[1]}));
        var days = new ArrayList<BannerStatsRow>();
        for (var day = end; !day.isBefore(start); day = day.minusDays(1)) {
            var counts = byDay.getOrDefault(day, new long[2]);
            days.add(row(bannerId, day.toString(), null, false, null, null, counts[0], counts[1]));
        }
        return days;
    }

    private static BannerStatsRow row(Long id, String label, String group, boolean moved, String type, String deletedOn,
                                      long impressions, long clicks) {
        return new BannerStatsRow(id, label, group, moved, type, deletedOn, impressions, clicks, Rates.percent(clicks, impressions));
    }
}
