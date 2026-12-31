package com.javaboard.dto.analytics;

import com.javaboard.dto.common.StatsMonth;

import java.util.List;

/**
 * The User-Agent statistics screen: every day of the chosen month and every month of its year (requests, blocked,
 * different User-Agents).
 */
public record AgentStatsView(StatsMonth shown, List<Row> days, Row monthTotal, long dayMax,
                             List<Row> months, long monthMax, Row yearTotal) {

    /** One day or month; {@code agents} is how many different User-Agents it had. */
    public record Row(String label, long requests, long blocked, long agents) {
    }
}
