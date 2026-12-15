package com.javaboard.service.mcp;

import org.springframework.http.HttpStatus;

/**
 * An OAuth error answered as {@code {"error": code, "error_description": description}} (RFC 6749 5.2, RFC 7591 3.2.2)
 * by the MCP connector's registration and token endpoints.
 */
public class McpOAuthException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public McpOAuthException(HttpStatus status, String code, String description) {
        super(description);
        this.status = status;
        this.code = code;
    }

    public static McpOAuthException invalidRequest(String description) {
        return new McpOAuthException(HttpStatus.BAD_REQUEST, "invalid_request", description);
    }

    public static McpOAuthException invalidGrant(String description) {
        return new McpOAuthException(HttpStatus.BAD_REQUEST, "invalid_grant", description);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
