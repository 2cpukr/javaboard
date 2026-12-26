package com.javaboard.dto.banner;

import java.time.LocalDate;
import java.util.List;

/**
 * The banner statistics page: totals per banner in the period. {@code groups} are the group names to choose from,
 * {@code group} and {@code query} (part of a name) the search, null when not given.
 */
public record BannerStatsView(List<String> groups, String group, String query, LocalDate from, LocalDate to,
                              List<BannerStatsRow> banners, BannerStatsRow total) {
}
