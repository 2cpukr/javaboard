package com.javaboard.controller.admin.analytics;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.agentview.AgentAddressService;
import com.javaboard.service.analytics.UserAgentTrail;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** "User-Agent로 IP 보기": where a User-Agent of "User-Agent 찾기" came from, opened by clicking it there. */
@AdminMenu(UserAgentTrail.MENU)
@AdminPage
public class AgentAddressesPageAdminController {

    private final AgentAddressService addresses;

    public AgentAddressesPageAdminController(AgentAddressService addresses) {
        this.addresses = addresses;
    }

    /** {@code id} is a row of the daily statistics, which stands for its User-Agent. */
    @GetMapping(value = "/admin/agent-search/{id:\\d+}", produces = MediaType.TEXT_HTML_VALUE)
    public String agentAddressesPage(@PathVariable long id, Model model) {
        model.addAttribute("agent", addresses.of(id));
        model.addAttribute("log", UserAgentTrail.LOG);
        model.addAttribute("maxAddresses", AgentAddressService.MAX_ADDRESSES);
        return "admin/agent-addresses";
    }
}
