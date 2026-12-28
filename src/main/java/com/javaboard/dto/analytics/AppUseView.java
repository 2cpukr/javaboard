package com.javaboard.dto.analytics;

import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.StackedChart;

import java.util.List;

/**
 * Who used the app in a period and what they opened: a row per day, all of them added up, the screens opened most first
 * and the two drawings (Android and iPhone together, the iPhone at the foot).
 *
 * @param averageVisitors visitors a day, from the period's first day that had any
 */
public record AppUseView(DateRange period, List<Row> days, Row total, long averageVisitors, List<Screen> screens,
                         StackedChart visitors, StackedChart views) {

    public record Row(String label, AppSplit visitors, AppSplit views) {
    }

    /** A screen's views, and how long its two bars are in percent of the most opened screen's. */
    public record Screen(String name, AppSplit views, double androidWidth, double iosWidth) {
    }
}
