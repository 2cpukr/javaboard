package com.javaboard.dto.analytics;

import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.StackedChart;

import java.util.List;

/**
 * The app's traffic in a period: a row per day, all of them added up and the two drawings above the table (Android and
 * iPhone together, the iPhone at the foot).
 */
public record AppTrafficView(DateRange period, List<Row> days, Row total, StackedChart requests, StackedChart bytes) {

    /** One number of the two platforms. */
    public record Split(long android, long ios) {

        public long total() {
            return android + ios;
        }

        /** Android's part of both, in whole percent; the iPhone's is the rest of 100. */
        public long androidPercent() {
            return total() == 0 ? 0 : Math.round(android * 100.0 / total());
        }
    }

    public record Row(String label, Split requests, Split bytes) {
    }
}
