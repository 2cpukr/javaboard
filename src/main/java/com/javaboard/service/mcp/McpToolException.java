package com.javaboard.service.mcp;

/** A tool call the caller can fix (unknown board, closed post, bad arguments): answered as a tool error, not a fault. */
public class McpToolException extends RuntimeException {

    public McpToolException(String message) {
        super(message);
    }
}
