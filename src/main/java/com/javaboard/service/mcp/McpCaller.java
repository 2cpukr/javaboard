package com.javaboard.service.mcp;

import org.springframework.security.core.Authentication;

/**
 * Who calls an MCP tool: a visitor ({@code userId} {@code null}, {@code authentication} {@code null}) by their address,
 * or a signed-in member through an AI app they allowed ({@code clientId}, its row id). {@code write}: that app may write for them
 * (they ticked it, and administrators have writing on). {@code site} is the site's address for the links in answers.
 */
public record McpCaller(Authentication authentication, Long userId, Long clientId, boolean write, String ipAddress, String userAgent, String site) {

    public boolean member() {
        return userId != null;
    }

    /** The absolute address of a site path. */
    public String link(String path) {
        return site + path;
    }
}
