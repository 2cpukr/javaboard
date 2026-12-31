package com.javaboard.dto.analytics;

import com.javaboard.dto.common.StatsMonth;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * "User-Agent 찾기": the User-Agents with the most requests on the chosen day or, without one, in the month.
 *
 * @param months the months to choose from, newest first
 * @param day    the chosen day, or {@code null} for the whole month
 * @param count  how many different User-Agents the day or month had, that {@code filter} keeps
 */
public record AgentListView(StatsMonth shown, List<YearMonth> months, LocalDate day, List<Agent> agents, long count,
                            AgentFilter filter) {

    /**
     * One User-Agent: whether it looks like a robot or like a browser nobody uses any more, and the block rule it now
     * matches ({@code null} when none). {@code id} opens where it came from.
     */
    public record Agent(Long id, String userAgent, long requests, long blocked, boolean robot, boolean old, String rule) {
    }
}
