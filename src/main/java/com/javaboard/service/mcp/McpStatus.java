package com.javaboard.service.mcp;

import org.springframework.stereotype.Component;

/**
 * Whether each MCP address is open and who used it lately, for the admin dashboard card and the AI connection page
 * ("AI 연결 (MCP)"): a count means something only for an open address, so a closed one shows none.
 */
@Component
public class McpStatus {

    /** One address: open or closed, and its callers within the current visitors window (0 while closed). */
    public record Side(boolean open, long callers) {
    }

    public record View(Side members, Side visitors) {
    }

    private final McpSettings settings;
    private final McpActiveCallers callers;

    public McpStatus(McpSettings settings, McpActiveCallers callers) {
        this.settings = settings;
        this.callers = callers;
    }

    public View now() {
        var active = callers.now();
        boolean member = settings.memberEnabled();
        boolean guest = settings.guestEnabled();
        return new View(new Side(member, member ? active.members() : 0), new Side(guest, guest ? active.addresses() : 0));
    }
}
