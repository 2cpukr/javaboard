package com.javaboard.dto.analytics;

import com.javaboard.dto.common.StatsMonth;

import java.time.LocalDate;
import java.util.List;

/**
 * The User-Agent statistics screen: every day of the chosen month and every month of its year (requests, blocked,
 * different User-Agents), and the User-Agents with the most requests on the chosen day or, without one, in the month.
 *
 * @param day        the chosen day, or {@code null} for the whole month
 * @param agentCount how many different User-Agents the day or month had, that {@code filter} keeps
 */
public record AgentStatsView(StatsMonth shown, LocalDate day, List<Row> days, Row monthTotal, long dayMax,
                             List<Row> months, long monthMax, Row yearTotal, List<Agent> agents, long agentCount,
                             AgentFilter filter) {

    /** One day or month; {@code agents} is how many different User-Agents it had. */
    public record Row(String label, long requests, long blocked, long agents) {
    }

    /**
     * One User-Agent of the top list: whether it looks like a robot or like a browser nobody uses any more, and the block rule it now matches
     * ({@code null} when none). {@code id} opens where it came from.
     */
    public record Agent(Long id, String userAgent, long requests, long blocked, boolean robot, boolean old, String rule) {
    }
}
