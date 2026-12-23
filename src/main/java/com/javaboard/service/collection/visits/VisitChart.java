package com.javaboard.service.collection.visits;

import com.javaboard.dto.collection.CollectionVisitsView.Bar;
import com.javaboard.dto.collection.CollectionVisitsView.Chart;
import com.javaboard.dto.collection.CollectionVisitsView.Range;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/** The bars of the last 7 or 30 days, or of the last 12 months. */
enum VisitChart {
    WEEK("7", "7일", 7),
    MONTH("30", "30일", 30),
    YEAR("year", "1년", 12);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MM-dd");
    private static final DateTimeFormatter SHORT_MONTH = DateTimeFormatter.ofPattern("yy-MM");
    /** The highest bar leaves room for its number above. */
    private static final double HIGHEST = 86;
    /** With more bars than this only some labels fit, and the texts at the ends lean inwards. */
    private static final int FEW = 7;
    private static final int LABELS = 5;

    private final String id;
    private final String label;
    private final int bars;

    VisitChart(String id, String label, int bars) {
        this.id = id;
        this.label = label;
        this.bars = bars;
    }

    static VisitChart of(String id) {
        return Arrays.stream(values()).filter(chart -> chart.id.equals(id)).findFirst().orElse(MONTH);
    }

    LocalDate from(LocalDate today) {
        return this == YEAR ? YearMonth.from(today).minusMonths(bars - 1L).atDay(1) : today.minusDays(bars - 1L);
    }

    Chart draw(Map<LocalDate, Long> days, LocalDate today) {
        var labels = new ArrayList<String>();
        var numbers = new long[bars];
        for (int at = 0; at < bars; at++) {
            if (this == YEAR) {
                var month = YearMonth.from(from(today)).plusMonths(at);
                labels.add(SHORT_MONTH.format(month));
                numbers[at] = days.entrySet().stream().filter(day -> YearMonth.from(day.getKey()).equals(month))
                        .mapToLong(Map.Entry::getValue).sum();
            } else {
                var day = from(today).plusDays(at);
                labels.add(DAY.format(day));
                numbers[at] = days.getOrDefault(day, 0L);
            }
        }
        long max = LongStream.of(numbers).max().orElse(0);
        int highest = IntStream.range(0, bars).filter(at -> numbers[at] == max).findFirst().orElse(0);
        var ranges = Arrays.stream(values()).map(chart -> new Range(chart.id, chart.label)).toList();
        return new Chart(id, ranges, IntStream.range(0, bars)
                .mapToObj(at -> bar(at, labels.get(at), numbers[at], max, at == highest || at == bars - 1)).toList());
    }

    private Bar bar(int at, String label, long visits, long max, boolean marked) {
        var x = rounded((at + 0.5) * 100 / bars);
        var y = rounded(max == 0 ? 100 : 100 - visits * HIGHEST / max);
        var anchor = bars <= FEW ? "middle" : at == 0 ? "start" : at == bars - 1 ? "end" : "middle";
        var textX = switch (anchor) {
            case "start" -> 0;
            case "end" -> 100;
            default -> x;
        };
        return new Bar(label, visits, x, y, bars <= FEW || labelled(at), marked && visits > 0, anchor, textX);
    }

    /** Evenly spread, the first and the last among them. */
    private boolean labelled(int at) {
        return IntStream.range(0, LABELS).anyMatch(label -> Math.round(label * (bars - 1.0) / (LABELS - 1)) == at);
    }

    private static double rounded(double percent) {
        return Math.round(percent * 100) / 100.0;
    }
}
