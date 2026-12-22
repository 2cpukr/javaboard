package com.javaboard.controller.mcp;

import com.javaboard.service.mcp.McpActiveCallers;
import com.javaboard.service.mcp.McpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.http.HttpRequest;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The AI app a visitor's MCP call comes from, as it says itself, for the administrators' 현재 접속자 list. */
class McpAgentsTest extends McpTestSupport {

    @Autowired
    private McpActiveCallers callers;

    @Autowired
    private com.javaboard.service.mcp.McpAgents agents;

    @BeforeEach
    void nobody() {
        ((Map<?, ?>) ReflectionTestUtils.getField(callers, "lastCalls")).clear();
        ((Map<?, ?>) ReflectionTestUtils.getField(agents, "introduced")).clear();
        open();
    }

    private void call(String method, String params, String userAgent, boolean modern) throws Exception {
        var request = request(GUEST).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setHeader(HttpHeaders.USER_AGENT, userAgent)
                .header("MCP-Protocol-Version", modern ? McpServer.LATEST : "2025-11-25")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}"));
        if (modern) {
            request.header("Mcp-Method", method).header("Mcp-Name", "list_boards");
        }
        var response = send(request);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private String agent() {
        assertThat(callers.list()).hasSize(1);
        return callers.list().getFirst().agent();
    }

    private static String modernCall(String clientInfo) {
        return "{\"name\":\"list_boards\",\"arguments\":{},\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\""
                + McpServer.LATEST + "\",\"io.modelcontextprotocol/clientInfo\":" + clientInfo + "}}";
    }

    @Test
    void theRequestsOwnClientInfoNamesTheApp() throws Exception {
        call("tools/call", modernCall("{\"name\":\"claude-ai\",\"title\":\"Claude\",\"version\":\"1\"}"), "node", true);
        assertThat(agent()).isEqualTo("Claude");
        call("tools/call", modernCall("{\"name\":\"\\u202e<b>" + "x".repeat(60) + "\"}"), "node", true);
        assertThat(agent()).as("shown shortened, without marks that turn the text").isEqualTo("<b>" + "x".repeat(37));
        call("tools/call", modernCall("\"not an object\""), "node", true);
        assertThat(agent()).isEqualTo("node");
    }

    @Test
    void anOlderAppIsKnownByHowItOpenedOrItsUserAgent() throws Exception {
        var tool = "{\"name\":\"list_boards\",\"arguments\":{}}";
        call("tools/call", tool, "openai-mcp/1.0.0 (ChatGPT)", false);
        assertThat(agent()).isEqualTo("openai-mcp");
        call("initialize", "{\"protocolVersion\":\"2025-11-25\",\"capabilities\":{},"
                + "\"clientInfo\":{\"name\":\"Cursor\",\"version\":\"1\"}}", "node-fetch/3", false);
        call("tools/call", tool, "node-fetch/3", false);
        assertThat(agent()).isEqualTo("Cursor");
        call("tools/call", tool, "python-httpx/0.28", false);
        assertThat(agent()).as("another app at the same address").isEqualTo("python-httpx");
    }
}
