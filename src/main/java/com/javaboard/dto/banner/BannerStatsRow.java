package com.javaboard.dto.banner;

/**
 * Impressions and clicks of one banner (or all of them) with the click-through rate in percent ("0.00"); {@code deletedOn}
 * is the day a deleted banner was deleted, else null. A banner moved to another group has a row for each; {@code moved}
 * marks those of the groups it was in before.
 */
public record BannerStatsRow(Long bannerId, String label, String groupName, boolean moved, String typeLabel, String deletedOn,
                             long impressions, long clicks, String clickRate) {
}
