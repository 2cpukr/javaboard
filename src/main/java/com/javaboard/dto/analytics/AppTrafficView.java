package com.javaboard.dto.analytics;

import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.StackedChart;

import java.util.List;

/**
 * The app's traffic in a period: a row per day, all of them added up and the two drawings above the table (Android and
 * iPhone together, the iPhone at the foot).
 */
public record AppTrafficView(DateRange period, List<Row> days, Row total, StackedChart requests, StackedChart bytes) {

    public record Row(String label, AppSplit requests, AppSplit bytes) {
    }
}
