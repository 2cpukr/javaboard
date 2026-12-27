package com.javaboard.dto.common;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;
import java.util.stream.IntStream;

/**
 * A bar per day of a number, one part of it at the foot (visitors and the members among them), against a scale of
 * round numbers. Places are in percent of the drawing, so it stretches with its box ({@code admin/stats ::
 * stackedChart}).
 */
public record StackedChart(List<Line> lines, List<Bar> bars) {

    /** About this many lines above the zero line. */
    private static final int LINES = 4;
    private static final double BAR_SHARE = 0.62;

    /** One day to draw; {@code title} is shown when the mouse rests on its bar. */
    public record Day(String label, String title, long whole, long foot) {
    }

    /** A line of the scale and its number, also as text. */
    public record Line(long number, String text, double y) {
    }

    /**
     * One day: the left edge, width and middle of its bar, the tops of the whole and of the part at its foot;
     * {@code labelled} when its label stands below.
     */
    public record Bar(Day day, double x, double width, double middle, double top, double footTop, boolean labelled) {
    }

    /**
     * The bars of {@code days}, oldest first.
     *
     * @param unit       what the scale's round numbers are counted in: 1, or a megabyte for bytes
     * @param text       a number of the scale as people read it
     * @param labelEvery every how many days a label stands, counted from the last, which always has one
     */
    public static StackedChart of(List<Day> days, long unit, LongFunction<String> text, int labelEvery) {
        long most = days.stream().mapToLong(Day::whole).max().orElse(0);
        long step = step(Math.ceilDiv(most, unit)) * unit;
        long highest = Math.max(1, Math.ceilDiv(most, step)) * step;
        var lines = new ArrayList<Line>();
        for (long number = 0; number <= highest; number += step) {
            lines.add(new Line(number, text.apply(number), top(number, highest)));
        }
        double slot = 100.0 / days.size();
        var bars = IntStream.range(0, days.size()).mapToObj(at -> {
            var day = days.get(at);
            double middle = (at + 0.5) * slot;
            return new Bar(day, rounded(middle - slot * BAR_SHARE / 2), rounded(slot * BAR_SHARE), rounded(middle),
                    top(day.whole(), highest), top(day.foot(), highest), (days.size() - 1 - at) % labelEvery == 0);
        }).toList();
        return new StackedChart(lines, bars);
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
