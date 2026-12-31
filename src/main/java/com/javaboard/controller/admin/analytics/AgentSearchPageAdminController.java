package com.javaboard.controller.admin.analytics;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.analytics.AgentFilter;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.UserAgentListService;
import com.javaboard.service.analytics.UserAgentTrail;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** "User-Agent 찾기": the busiest User-Agents of a month or a day, or those the search finds. */
@AdminMenu(value = UserAgentTrail.MENU, label = "User-Agent 찾기", group = "통계", order = 54,
        icon = "M15.75 15.75l-2.489-2.489m0 0a3.375 3.375 0 1 0-4.773-4.773 3.375 3.375 0 0 0 4.774 4.774ZM21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z")
@AdminPage
public class AgentSearchPageAdminController {

    private final UserAgentListService agents;

    public AgentSearchPageAdminController(UserAgentListService agents) {
        this.agents = agents;
    }

    @GetMapping(value = "/admin/agent-search", produces = MediaType.TEXT_HTML_VALUE)
    public String agentSearchPage(@RequestParam(required = false) String month, @RequestParam(required = false) String day,
                                  @RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean old,
                                  Model model) {
        model.addAttribute("list", agents.list(month, day, new AgentFilter(q, old)));
        model.addAttribute("topAgents", UserAgentListService.TOP_AGENTS);
        return "admin/agent-search";
    }
}
