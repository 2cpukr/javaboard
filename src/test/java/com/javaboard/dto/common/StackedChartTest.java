package com.javaboard.dto.common;

import com.javaboard.dto.common.StackedChart.Day;
import com.javaboard.service.common.ByteSizes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class StackedChartTest {

    @Test
    void theBarsStandAgainstRoundNumbers() {
        var chart = visitors(day("12-22", 2590, 460), day("12-23", 0, 0), day("오늘", 1500, 300));
        assertThat(chart.lines()).extracting(StackedChart.Line::number).containsExactly(0L, 1000L, 2000L, 3000L);
        assertThat(chart.lines().getFirst().y()).isEqualTo(100);
        assertThat(chart.lines().getLast().y()).isZero();
        assertThat(chart.bars()).extracting(StackedChart.Bar::top).containsExactly(13.67, 100.0, 50.0);
        assertThat(chart.bars()).extracting(StackedChart.Bar::footTop).containsExactly(84.67, 100.0, 90.0);
        assertThat(chart.bars()).extracting(StackedChart.Bar::labelled).as("every other day, always the last")
                .containsExactly(true, false, true);
    }

    @Test
    void fewOrNoVisitorsStillHaveAScale() {
        assertThat(visitors(day("오늘", 0, 0)).lines()).extracting(StackedChart.Line::number).containsExactly(0L, 1L);
        assertThat(visitors(day("오늘", 3, 0)).lines()).extracting(StackedChart.Line::number)
                .containsExactly(0L, 1L, 2L, 3L);
    }

    @Test
    void bytesAreCountedInRoundMegabytes() {
        long megabyte = 1024 * 1024;
        var chart = StackedChart.of(List.of(day("오늘", 486 * megabyte, megabyte)), megabyte, ByteSizes::format, 1);
        assertThat(chart.lines()).extracting(StackedChart.Line::text).containsExactly("0B", "200MB", "400MB", "600MB");
    }

    @Test
    void aYearOfDaysHasFewLabels() {
        var days = IntStream.range(0, 366).mapToObj(at -> day("d" + at, at, 0)).toList();
        var labelled = StackedChart.of(days, 1, Long::toString, 61).bars().stream().filter(StackedChart.Bar::labelled).toList();
        assertThat(labelled).hasSize(6);
        assertThat(labelled.getLast().day().label()).isEqualTo("d365");
    }

    private static StackedChart visitors(Day... days) {
        return StackedChart.of(List.of(days), 1, Long::toString, 2);
    }

    private static Day day(String label, long whole, long foot) {
        return new Day(label, label, whole, foot);
    }
}
