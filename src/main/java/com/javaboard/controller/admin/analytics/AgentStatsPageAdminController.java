package com.javaboard.controller.admin.analytics;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.UserAgentStatsQueryService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The User-Agent statistics screen: a month's days and its year's months; a day opens its User-Agents in "User-Agent 찾기". */
@AdminMenu(value = "agent-stats", label = "User-Agent 통계", group = "통계", order = 53,
        icon = "M9 17.25v1.007a3 3 0 0 1-.879 2.122L7.5 21h9l-.621-.621A3 3 0 0 1 15 18.257V17.25m6-12V15a2.25 2.25 0 0 1-2.25 2.25H5.25A2.25 2.25 0 0 1 3 15V5.25m18 0A2.25 2.25 0 0 0 18.75 3H5.25A2.25 2.25 0 0 0 3 5.25m18 0V12a2.25 2.25 0 0 1-2.25 2.25H5.25A2.25 2.25 0 0 1 3 12V5.25")
@AdminPage
public class AgentStatsPageAdminController {

    private final UserAgentStatsQueryService agents;

    public AgentStatsPageAdminController(UserAgentStatsQueryService agents) {
        this.agents = agents;
    }

    @GetMapping(value = "/admin/agent-stats", produces = MediaType.TEXT_HTML_VALUE)
    public String agentStatsPage(@RequestParam(required = false) String month, Model model) {
        model.addAttribute("stats", agents.stats(month));
        return "admin/agent-stats";
    }
}
