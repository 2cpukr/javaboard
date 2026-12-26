package com.javaboard.service.mcp;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The {@code WWW-Authenticate} answer of {@code /mcp/member} without a good token: where the AI app finds how to sign
 * in (protected resource metadata, RFC 9728) and the scope it asks for.
 */
public final class McpOAuthChallenge {

    public static final String SCOPE = "read";
    /** Posts and comments too, when the member ticks it on the consent page (while administrators have writing on). */
    public static final String WRITE_SCOPE = "write";

    private McpOAuthChallenge() {
    }

    /** What a connection may do, as OAuth names it. */
    public static String scopes(boolean write) {
        return write ? SCOPE + " " + WRITE_SCOPE : SCOPE;
    }

    /** For a request that carried no token. */
    public static String of(McpAddresses addresses, HttpServletRequest request) {
        return of(addresses, request, null);
    }

    /** {@code error} (e.g. {@code invalid_token}) for a token that is not good. */
    public static String of(McpAddresses addresses, HttpServletRequest request, String error) {
        return "Bearer resource_metadata=\"" + addresses.of(request, McpAddresses.PROTECTED_RESOURCE + McpAddresses.MEMBER_PATH)
                + "\", scope=\"" + SCOPE + "\"" + (error == null ? "" : ", error=\"" + error + "\"");
    }
}
