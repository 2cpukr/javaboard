package com.javaboard.dto.analytics;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A bar per day of its visitors, the members among them at the foot, against a scale of round numbers. Places are in
 * percent of the drawing, so it stretches with its box.
 */
public record VisitorsChart(List<Line> lines, List<Bar> bars) {

    /** About this many lines above the zero line. */
    private static final int LINES = 4;
    private static final double BAR_SHARE = 0.62;

    /** A line of the scale and its number. */
    public record Line(long number, double y) {
    }

    /**
     * One day: the left edge, width and middle of its bar, the tops of its visitors and of the members among them;
     * {@code labelled} when its label stands below (every other day, always the last).
     */
    public record Bar(String label, long visitors, long members, double x, double width, double middle, double top,
                      double membersTop, boolean labelled) {
    }

    /** The bars of {@code days}, oldest first. */
    public static VisitorsChart of(List<VisitStatsView.Row> days) {
        long most = days.stream().mapToLong(VisitStatsView.Row::visitors).max().orElse(0);
        long step = step(most);
        long highest = Math.max(1, Math.ceilDiv(most, step)) * step;
        var lines = new ArrayList<Line>();
        for (long number = 0; number <= highest; number += step) {
            lines.add(new Line(number, top(number, highest)));
        }
        double slot = 100.0 / days.size();
        var bars = IntStream.range(0, days.size()).mapToObj(at -> {
            var day = days.get(at);
            double middle = (at + 0.5) * slot;
            return new Bar(day.label(), day.visitors(), day.members(), rounded(middle - slot * BAR_SHARE / 2),
                    rounded(slot * BAR_SHARE), rounded(middle), top(day.visitors(), highest), top(day.members(), highest),
                    (days.size() - 1 - at) % 2 == 0);
        }).toList();
        return new VisitorsChart(lines, bars);
    }

    /** 1, 2 or 5 times a power of ten, the smallest that needs no more than {@link #LINES} lines. */
    private static long step(long most) {
        for (long power = 1; ; power *= 10) {
            for (int times : new int[]{1, 2, 5}) {
                if (times * power * LINES >= most) {
                    return times * power;
                }
            }
        }
    }

    private static double top(long number, long highest) {
        return rounded(100 - number * 100.0 / highest);
    }

    private static double rounded(double percent) {
        return Math.round(percent * 100) / 100.0;
    }
}
