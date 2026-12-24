package com.javaboard.controller.member;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.mcp.McpAuthorizationService;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpMemberCard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.javaboard.controller.site.SitePage;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The row "AI 앱" of 내 정보 ({@link MyInfoPage}): whether the member keeps their posts and comments away from AI apps, and
 * the AI apps they allowed, each with a button that ends its access. Shown while administrators keep the MCP connector
 * open to visitors or members.
 */
@SitePage
@RequestMapping("/my/ai")
public class MyAiController {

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
        return "redirect:" + McpAuthorizationService.CONNECTIONS + "&saved";
    }

    @PostMapping("/apps/{id}/delete")
    public String disconnect(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        authorization.disconnect(principal.getUserId(), id);
        return "redirect:" + McpAuthorizationService.CONNECTIONS + "&aiDisconnected";
    }

    /** The row's data ({@code ai}, {@link McpMemberCard}), or nothing while the connector is closed to everyone. */
    @Component
    static class Section implements MyInfoSection {

        private final McpMemberCard card;
        private final HttpServletRequest request;

        Section(McpMemberCard card, HttpServletRequest request) {
            this.card = card;
            this.request = request;
        }

        @Override
        public void show(Long userId, Model model) {
            card.of(userId, request).ifPresent(ai -> model.addAttribute("ai", ai));
        }
    }
}
