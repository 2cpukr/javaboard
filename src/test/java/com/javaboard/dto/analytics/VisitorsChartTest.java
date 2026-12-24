package com.javaboard.dto.analytics;

import com.javaboard.dto.analytics.VisitStatsView.Peak;
import com.javaboard.dto.analytics.VisitStatsView.Row;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VisitorsChartTest {

    @Test
    void theBarsStandAgainstRoundNumbers() {
        var chart = VisitorsChart.of(List.of(day("12-22", 2590, 460), day("12-23", 0, 0), day("오늘", 1500, 300)));
        assertThat(chart.lines()).extracting(VisitorsChart.Line::number).containsExactly(0L, 1000L, 2000L, 3000L);
        assertThat(chart.lines().getFirst().y()).isEqualTo(100);
        assertThat(chart.lines().getLast().y()).isZero();
        assertThat(chart.bars()).extracting(VisitorsChart.Bar::top).containsExactly(13.67, 100.0, 50.0);
        assertThat(chart.bars()).extracting(VisitorsChart.Bar::membersTop).containsExactly(84.67, 100.0, 90.0);
        assertThat(chart.bars()).extracting(VisitorsChart.Bar::labelled).as("every other day, always the last")
                .containsExactly(true, false, true);
    }

    @Test
    void fewOrNoVisitorsStillHaveAScale() {
        assertThat(VisitorsChart.of(List.of(day("오늘", 0, 0))).lines()).extracting(VisitorsChart.Line::number)
                .containsExactly(0L, 1L);
        assertThat(VisitorsChart.of(List.of(day("오늘", 3, 0))).lines()).extracting(VisitorsChart.Line::number)
                .containsExactly(0L, 1L, 2L, 3L);
    }

    private static Row day(String label, long visitors, long members) {
        return new Row(label, visitors, members, Peak.NONE);
    }
}
