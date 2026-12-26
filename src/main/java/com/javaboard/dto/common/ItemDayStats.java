package com.javaboard.dto.common;

import java.time.LocalDate;
import java.util.List;

/**
 * What was counted of one banner or popup on a day, or on all the days shown ({@code day} null): the browsers that saw it,
 * those that pressed its link, those per 100 that saw it ("0.00"), and of a popup those that pressed "다시 보지 않기". {@code places}: the
 * same in each of {@link ItemStatsView#places()}, in their order; empty when they are not told apart.
 */
public record ItemDayStats(LocalDate day, long impressions, long clicks, String clickRate, long hides,
                           List<ItemDayStats> places) {

    /** The same with what was counted in each place. */
    public ItemDayStats in(List<ItemDayStats> places) {
        return new ItemDayStats(day, impressions, clicks, clickRate, hides, places);
    }
}
