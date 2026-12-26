package com.javaboard.service.mcp;

import java.util.Map;

/**
 * One tool of the MCP connector. A new tool is a new bean: {@link McpServer} lists and calls every one.
 * {@link #inputSchema()} is a JSON Schema object; {@link #call} answers what the AI app is given (turned into JSON
 * text) and names the board it was on, for the call statistics.
 */
public interface McpTool {

    /** What a call answers, and the board it was on ({@code null}: none). */
    record Result(Object content, Long boardId) {
    }

    String name();

    String title();

    String description();

    Map<String, Object> inputSchema();

    /** Only for signed-in members ({@code /mcp/member}). */
    default boolean membersOnly() {
        return false;
    }

    /** Writes on the site: only listed and called for a caller whose member allowed it ({@link McpCaller#write}). */
    default boolean writes() {
        return false;
    }

    /** {@link McpToolException} for a call the caller can fix. */
    Result call(McpCaller caller, McpArguments arguments);
}
