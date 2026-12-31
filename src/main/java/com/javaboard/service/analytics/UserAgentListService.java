package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.analytics.AgentFilter;
import com.javaboard.dto.analytics.AgentListView;
import com.javaboard.dto.common.StatsMonth;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import com.javaboard.repository.analytics.UserAgentSearch;
import com.javaboard.service.block.UserAgentRules;
import com.javaboard.service.visitor.OldBrowser;
import com.javaboard.service.visitor.VisitorAgent;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Lists the User-Agents of a month or a day for "User-Agent 찾기" ({@link UserAgentStatsQueryService} has the totals). */
@Service
public class UserAgentListService {

    public static final int TOP_AGENTS = 100;
    /** This month and the year before it; the statistics are kept a little longer than a year by default. */
    private static final int MONTHS = 13;

    private final UserAgentDailyStatRepository stats;
    private final UserAgentSearch search;
    private final UserAgentMonths monthly;
    private final UserAgentRules rules;
    private final StorageTimeZone storageTimeZone;

    public UserAgentListService(UserAgentDailyStatRepository stats, UserAgentSearch search, UserAgentMonths monthly,
                                UserAgentRules rules, StorageTimeZone storageTimeZone) {
        this.stats = stats;
        this.search = search;
        this.monthly = monthly;
        this.rules = rules;
        this.storageTimeZone = storageTimeZone;
    }

    /**
     * {@code month} as {@code yyyy-MM} (this month when missing, unreadable or in the future); {@code day} as
     * {@code yyyy-MM-dd} or as the day of that month ({@code 5}) narrows the list to one day of it.
     */
    @Transactional(readOnly = true)
    public AgentListView list(String month, String day, AgentFilter filter) {
        var shown = StatsMonth.of(month, LocalDate.now(storageTimeZone.zone()));
        var chosenDay = day(day, shown);
        var from = chosenDay != null ? chosenDay : shown.firstDay();
        var to = chosenDay != null ? chosenDay : shown.lastDay();
        var found = filter.isAll()
                ? new UserAgentSearch.Found(stats.topAgents(from, to, PageRequest.of(0, TOP_AGENTS)),
                        chosenDay != null ? stats.countAgents(from, to) : monthly.of(shown.month(), shown.today()).agents())
                : search.find(from, to, filter.text(), filter.old() ? OldBrowser.signs() : List.of(), TOP_AGENTS);
        var currentRules = rules.rules();
        var agents = found.agents().stream().map(agent -> new AgentListView.Agent(agent.id(), agent.userAgent(),
                        agent.requests(), agent.blocked(), VisitorAgent.isRobot(agent.userAgent()),
                        OldBrowser.sign(agent.userAgent()).isPresent(), rule(currentRules, agent.userAgent())))
                .toList();
        return new AgentListView(shown, months(shown), chosenDay, agents, found.count(), filter);
    }

    private String rule(List<String> currentRules, String userAgent) {
        if (userAgent.isEmpty()) {
            return rules.blocksEmpty() ? UserAgentRules.EMPTY_RULE : null;
        }
        return UserAgentRules.matching(currentRules, userAgent).orElse(null);
    }

    private static List<YearMonth> months(StatsMonth shown) {
        var current = YearMonth.from(shown.today());
        var recent = IntStream.range(0, MONTHS).mapToObj(current::minusMonths).toList();
        return recent.contains(shown.month()) ? recent : Stream.concat(recent.stream(), Stream.of(shown.month())).toList();
    }

    /** The select sends the day as a number, so choosing another month keeps it; links send the whole date. */
    private static LocalDate day(String day, StatsMonth shown) {
        if (day == null || day.isBlank()) {
            return null;
        }
        try {
            var text = day.strip();
            var chosen = text.length() <= 2 ? shown.firstDay().withDayOfMonth(Integer.parseInt(text)) : LocalDate.parse(text);
            return shown.contains(chosen) ? chosen : null;
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
    }
}
