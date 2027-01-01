package com.javaboard.dto.analytics;

import com.javaboard.dto.common.StackedChart;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * What Google Analytics counted in the last {@code days} whole days, up to yesterday.
 *
 * @param property the name of what was counted, as it is at Google
 * @param busiest the weekday and hour with the most visitors, or {@code null} when nobody came
 * @param readAt  when Google gave these numbers
 */
public record GoogleAnalyticsView(String property, int days, Tile visitors, Tile newVisitors, Tile views, Tile stay,
                                  List<Day> byDay, StackedChart chart, List<Post> posts, List<Share> sources,
                                  List<Share> devices, List<Share> browsers, List<Share> regions,
                                  List<WeekDay> week, String busiest, Instant readAt) {

    /** A number as text and by how many percent it is more (or, negative, less) than in the days before; {@code null} when those had none. */
    public record Tile(String value, Integer change) {
    }

    public record Day(LocalDate day, long visitors) {
    }

    /** A post by its path below the site's address; {@code board} is {@code null} when the title does not tell it. */
    public record Post(String path, String title, String board, long views, String stay) {
    }

    /** One of a few kinds: its visitors, their share of all in percent, and its bar's length in percent of the longest. */
    public record Share(String name, long visitors, long percent, double width) {
    }

    /** A weekday's 24 hours. */
    public record WeekDay(String name, List<Hour> hours) {
    }

    /** {@code level}: 0 (fewest) to 5 of the busiest hour's visitors. */
    public record Hour(int hour, long visitors, int level) {
    }
}
