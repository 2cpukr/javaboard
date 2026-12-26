package com.javaboard.dto.common;

import java.time.LocalDate;
import java.util.List;

/**
 * The statistics of one banner or popup: what it is ({@code deletedOn}: the day it was deleted, else null; {@code imageUrl}
 * null: no picture; {@code place}: where on the site), the days shown (both null: it has not been on the site yet), their
 * counts together and by day (newest first, zeros included), and the most impressions of a day, which scales the bars.
 * {@code whole}: these are all the days it has been on the site, not days asked for; {@code cut}: only the last ones of them.
 */
public record ItemStatsView(Long id, String name, String deletedOn, String imageUrl, String place, LocalDate from, LocalDate to,
                            boolean whole, boolean cut, ItemDayStats total, List<ItemDayStats> days, long maxImpressions) {
}
