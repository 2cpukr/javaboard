package com.javaboard.controller.member;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.mcp.McpAddresses;
import com.javaboard.service.mcp.McpAuthorizationService;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpSettings;
import com.javaboard.service.settings.DisplayTime;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.javaboard.controller.site.SitePage;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 마이페이지 "AI 앱(MCP)": whether the member keeps their posts and comments away from AI apps, and the AI apps they
 * allowed, each with a button that ends its access. Shown while administrators keep the MCP connector open to visitors
 * or members.
 */
@SitePage
@RequestMapping("/my/ai")
public class MyAiController {

    /** One allowed AI app as the card lists it. */
    public record App(Long id, String name, String connectedAt, String lastUsedAt) {
    }

    private final McpHiddenMembers hidden;
    private final McpAuthorizationService authorization;

    public MyAiController(McpHiddenMembers hidden, McpAuthorizationService authorization) {
        this.hidden = hidden;
        this.authorization = authorization;
    }

    @PostMapping
    public String choose(@RequestParam(defaultValue = "false") boolean hide,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        hidden.choose(principal.getUserId(), hide);
        return "redirect:/my/profile?aiSaved#ai";
    }

    @PostMapping("/apps/{id}/delete")
    public String disconnect(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        authorization.disconnect(principal.getUserId(), id);
        return "redirect:/my/profile?aiDisconnected#ai";
    }

    /** The card's data ({@code ai}), or nothing while the connector is closed to everyone. */
    @Component
    static class Section implements MyHomeSection {

        private final McpSettings settings;
        private final McpHiddenMembers hidden;
        private final McpAuthorizationService authorization;
        private final DisplayTime displayTime;
        private final McpAddresses addresses;
        private final HttpServletRequest request;

        Section(McpSettings settings, McpHiddenMembers hidden, McpAuthorizationService authorization,
                DisplayTime displayTime, McpAddresses addresses, HttpServletRequest request) {
            this.settings = settings;
            this.hidden = hidden;
            this.authorization = authorization;
            this.displayTime = displayTime;
            this.addresses = addresses;
            this.request = request;
        }

        /**
         * {@code apps} only when members may connect AI apps (their list is read only then); {@code memberUrl}: the
         * address to put in an AI app's connector settings.
         */
        public record Card(boolean hidden, boolean apps, List<App> connected, String memberUrl) {
        }

        @Override
        public void show(Long userId, Model model) {
            boolean members = settings.memberEnabled();
            if (!members && !settings.guestEnabled()) {
                return;
            }
            var connected = members ? authorization.connections(userId).stream()
                    .map(app -> new App(app.id(), app.appName(), displayTime.format(app.connectedAt()),
                            displayTime.format(app.lastUsedAt()))).toList() : List.<App>of();
            model.addAttribute("ai", new Card(hidden.choice(userId), members, connected,
                    addresses.of(request, McpAddresses.MEMBER_PATH)));
        }
    }
}
