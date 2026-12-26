package com.javaboard.service.banner;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.ItemStatsView;
import com.javaboard.dto.banner.BannerStatsRow;
import com.javaboard.dto.banner.BannerStatsView;
import com.javaboard.repository.banner.BannerDailyStatRepository;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.repository.banner.DeletedBannerRepository;
import com.javaboard.service.common.ItemStats;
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
import java.util.Optional;

/**
 * Banner statistics for the admin menu {@value #MENU}: impressions, clicks and click-through rate of every banner in a
 * period (at most {@link ItemStats#MAX_DAYS} days, default the last {@link ItemStats#DEFAULT_DAYS}), or of one banner by day.
 * Deleted banners follow the others when they have counts in the period. Counts stay with the group a banner was in that
 * day: one moved to another group has a row for each. Days are dates of the storage time zone; counts still in memory
 * ({@link BannerCounter}) are not included yet.
 */
@Service
public class BannerStatsQueryService {

    public static final String MENU = "banner-stats";

    private final BannerDailyStatRepository stats;
    private final BannerRepository banners;
    private final DeletedBannerRepository deletedBanners;
    private final BannerGroupRepository groups;
    private final ItemStats itemStats;
    private final StorageTimeZone storageTimeZone;
    private final DisplayTime displayTime;

    public BannerStatsQueryService(BannerDailyStatRepository stats, BannerRepository banners,
                                   DeletedBannerRepository deletedBanners, BannerGroupRepository groups,
                                   ItemStats itemStats, StorageTimeZone storageTimeZone, DisplayTime displayTime) {
        this.stats = stats;
        this.banners = banners;
        this.deletedBanners = deletedBanners;
        this.groups = groups;
        this.itemStats = itemStats;
        this.storageTimeZone = storageTimeZone;
        this.displayTime = displayTime;
    }

    /**
     * {@code from}/{@code to} may be missing (last 30 days) or swapped; a longer period is cut to its last 366 days.
     * {@code group} (a group's name) and {@code query} (part of a banner's name) narrow the banners and the total.
     */
    @Transactional(readOnly = true)
    public BannerStatsView stats(LocalDate from, LocalDate to, String group, String query) {
        var range = DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), ItemStats.DEFAULT_DAYS, ItemStats.MAX_DAYS);
        var start = range.from();
        var end = range.to();
        Map<Long, Map<String, long[]>> totals = new HashMap<>(); // By banner, then the group it was in.
        for (var row : stats.totals(start, end)) {
            totals.computeIfAbsent((Long) row[0], id -> new LinkedHashMap<>())
                    .put((String) row[1], new long[]{((Number) row[2]).longValue(), ((Number) row[3]).longValue()});
        }
        var all = new ArrayList<BannerStatsRow>();
        var others = new HashSet<>(totals.keySet());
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
        var groupNames = all.stream().map(BannerStatsRow::groupName).distinct().toList();
        var chosenGroup = NameSearch.text(group);
        var text = NameSearch.text(query);
        var rows = all.stream().filter(row -> chosenGroup == null || chosenGroup.equals(row.groupName()))
                .filter(row -> NameSearch.matches(row.label(), text)).toList();
        var total = row(null, "합계", null, false, null, null, rows.stream().mapToLong(BannerStatsRow::impressions).sum(),
                rows.stream().mapToLong(BannerStatsRow::clicks).sum());
        return new BannerStatsView(groupNames, chosenGroup, text, start, end, rows, total);
    }

    /** One banner by day: the days asked for, or all it has been shown; empty when there never was such a banner. */
    @Transactional(readOnly = true)
    public Optional<ItemStatsView> one(Long id, LocalDate from, LocalDate to) {
        return banners.findById(id)
                .map(banner -> new ItemStats.Item(id, banner.getName(), null, BannerImageStore.url(banner.getImageFile()),
                        banner.getGroup().getSlot().label(), banner.getCreatedAt(), banner.getStartsAt(), banner.getEndsAt()))
                .or(() -> deletedBanners.findById(id).map(banner -> ItemStats.Item.deleted(id, banner.getName(),
                        displayTime.formatDate(banner.getDeletedAt()), banner.getGroupName())))
                .map(item -> itemStats.view(item, from, to, stats.countedDays(id), (start, end) -> stats.daily(id, start, end)
                        .stream().map(day -> new ItemStats.Counts(day.getStatDate(), day.getImpressions(), day.getClicks(), 0))
                        .toList()));
    }

    /** The names of the banner groups there are, to choose from beside one banner. */
    @Transactional(readOnly = true)
    public List<String> groupNames() {
        return groups.findAllByOrderBySortOrderAscIdAsc().stream().map(BannerGroup::getName).toList();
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

    private static BannerStatsRow row(Long id, String label, String group, boolean moved, String type, String deletedOn,
                                      long impressions, long clicks) {
        return new BannerStatsRow(id, label, group, moved, type, deletedOn, impressions, clicks, Rates.percent(clicks, impressions));
    }
}
