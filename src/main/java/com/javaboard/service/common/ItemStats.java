package com.javaboard.service.common;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.ItemDayStats;
import com.javaboard.dto.common.ItemPlaceStats;
import com.javaboard.dto.common.ItemStatsView;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The statistics of one thing shown on the site for a period (a banner, a popup). Unless days are asked for they are of all
 * the days it has been shown, at most the last {@value #MAX_DAYS}: what its advertiser asks for. Days are dates of the
 * storage time zone, as the counts are.
 */
@Component
public class ItemStats {

    /** The days of a list without any asked for, and the most days of a list or an item. */
    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 366;

    /**
     * What there is to say of it, and its period: from {@code startsAt} (null: since it was made) until {@code endsAt} (null: open);
     * {@code places} are those it is counted apart in now (none: it is not).
     */
    public record Item(Long id, String name, String deletedOn, String imageUrl, String place,
                       List<Place> places, Instant createdAt, Instant startsAt, Instant endsAt) {

        /** A deleted one, of which only its name, its place and the counts were kept. */
        public static Item deleted(Long id, String name, String deletedOn, String place) {
            return new Item(id, name, deletedOn, null, place, List.of(), null, null, null);
        }
    }

    /** One of the places on the site a thing is counted apart in; lists follow {@code order}. */
    public record Place(int order, String key, String label) {
    }

    /** What was counted on a day, in {@code place} (null: places are not told apart); hides ("다시 보지 않기") are a popup's. */
    public record Counts(LocalDate day, Place place, long impressions, long clicks, long hides) {
    }

    private final StorageTimeZone storageTimeZone;

    public ItemStats(StorageTimeZone storageTimeZone) {
        this.storageTimeZone = storageTimeZone;
    }

    /**
     * {@code from}/{@code to} are the days asked for, both null for all of them.
     *
     * @param place   the key of the place whose days are asked for, null for all of them together
     * @param counted the first and the last day with counts, both null without any
     * @param read    the counts of the days from one to another, those without any left out
     */
    public ItemStatsView view(Item item, LocalDate from, LocalDate to, String place, DateRange counted,
                              BiFunction<LocalDate, LocalDate, List<Counts>> read) {
        var today = LocalDate.now(storageTimeZone.zone());
        boolean whole = from == null && to == null;
        var wanted = whole ? shown(item, counted, today, storageTimeZone.zone()) : new DateRange(from, to);
        if (wanted == null) {
            return view(item, null, false, false, null, List.of());
        }
        var days = DateRange.of(wanted.from(), wanted.to(), today, DEFAULT_DAYS, MAX_DAYS);
        return view(item, days, whole, whole && days.from().isAfter(wanted.from()), place, read.apply(days.from(), days.to()));
    }

    /**
     * From the first day it was shown to the last one so far, null when it has not been yet: the days of its period, and any
     * others with counts (the period may have been changed since).
     */
    static DateRange shown(Item item, DateRange counted, LocalDate today, ZoneId zone) {
        var from = counted.from();
        var to = counted.to();
        if (item.createdAt() != null) {
            var start = item.startsAt() == null || item.startsAt().isBefore(item.createdAt()) ? item.createdAt() : item.startsAt();
            var first = LocalDate.ofInstant(start, zone);
            var last = item.endsAt() == null ? today : LocalDate.ofInstant(item.endsAt().minusNanos(1), zone);
            last = last.isAfter(today) ? today : last;
            if (!first.isAfter(last)) {
                from = from == null || first.isBefore(from) ? first : from;
                to = to == null || last.isAfter(to) ? last : to;
            }
        }
        return from == null ? null : new DateRange(from, to);
    }

    private static ItemStatsView view(Item item, DateRange days, boolean whole, boolean cut, String asked, List<Counts> counts) {
        // Those it is in now and those with counts; told apart only when there are several.
        var places = Stream.concat(item.places().stream(), counts.stream().map(Counts::place).filter(Objects::nonNull))
                .distinct().sorted(Comparator.comparingInt(Place::order)).toList();
        if (places.size() < 2) {
            places = List.of();
        }
        var inPlaces = places.stream().map(place -> new ItemPlaceStats(place.key(), place.label(), sum(null, in(place, counts)))).toList();
        var one = places.stream().filter(place -> place.key().equals(asked)).findFirst().orElse(null);
        var columns = one == null ? places : List.<Place>of();
        var byDay = (one == null ? counts : in(one, counts)).stream().collect(Collectors.groupingBy(Counts::day));
        var rows = days == null ? List.<ItemDayStats>of()
                : days.from().datesUntil(days.to().plusDays(1)).map(day -> {
                    var counted = byDay.getOrDefault(day, List.of());
                    return sum(day, counted).in(columns.stream().map(place -> sum(day, in(place, counted))).toList());
                }).toList().reversed();
        return new ItemStatsView(item.id(), item.name(), item.deletedOn(), item.imageUrl(), item.place(),
                days == null ? null : days.from(), days == null ? null : days.to(), whole, cut, sum(null, counts), inPlaces,
                one == null ? null : one.key(), rows, rows.stream().mapToLong(ItemDayStats::impressions).max().orElse(0));
    }

    private static List<Counts> in(Place place, List<Counts> counts) {
        return counts.stream().filter(count -> place.equals(count.place())).toList();
    }

    private static ItemDayStats sum(LocalDate day, List<Counts> counts) {
        long impressions = counts.stream().mapToLong(Counts::impressions).sum();
        long clicks = counts.stream().mapToLong(Counts::clicks).sum();
        return new ItemDayStats(day, impressions, clicks, Rates.percent(clicks, impressions),
                counts.stream().mapToLong(Counts::hides).sum(), List.of());
    }
}
