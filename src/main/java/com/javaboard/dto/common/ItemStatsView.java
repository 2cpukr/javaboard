package com.javaboard.dto.common;

import java.time.LocalDate;
import java.util.List;

/**
 * The statistics of one banner or popup: what it is ({@code deletedOn}: the day it was deleted, else null; {@code imageUrl}
 * null: no picture; {@code place}: where on the site), the days shown (both null: it has not been on the site yet), their
 * counts together and by day (newest first, zeros included), and the most impressions of a day, which scales the bars.
 * {@code whole}: these are all the days it has been on the site, not days asked for; {@code cut}: only the last ones of them.
 * {@code places}: what each place counted, empty unless there are several; {@code chosenPlace}: the key of the one whose days
 * these are, null for all places together.
 */
public record ItemStatsView(Long id, String name, String deletedOn, String imageUrl, String place, LocalDate from, LocalDate to,
                            boolean whole, boolean cut, ItemDayStats total, List<ItemPlaceStats> places, String chosenPlace,
                            List<ItemDayStats> days, long maxImpressions) {

    /** The most impressions of a place, which scales the places' bars. */
    public long maxInPlace() {
        return places.stream().mapToLong(place -> place.total().impressions()).max().orElse(0);
    }

    /** The name of the place whose days these are, null for all places together. */
    public String chosenLabel() {
        return places.stream().filter(place -> place.key().equals(chosenPlace)).map(ItemPlaceStats::label).findFirst().orElse(null);
    }
}
