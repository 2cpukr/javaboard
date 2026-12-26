package com.javaboard.controller.mcp;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.mcp.McpServer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Calls the MCP connector as an AI app does: JSON-RPC over POST, in the older revisions (initialize, no headers) or
 * the current one ({@code _meta} protocol version with the matching headers), and the OAuth steps a member's AI app
 * goes through. Settings changed by a test are put back after it.
 */
abstract class McpTestSupport extends BoardWebTest {

    protected static final String GUEST = "/mcp/guest";
    protected static final String MEMBER = "/mcp/member";
    protected static final String REDIRECT = "https://ai.example.com/callback";
    private static final Pattern RETURN_URL = Pattern.compile("id=\"oauth-return\" href=\"([^\"]+)\"");

    @Autowired
    protected BoardDirectory directory;

    @Autowired
    protected com.javaboard.service.mcp.McpUsageCounter usageCounter;

    @AfterEach
    void putSettingsBack() {
        // AI app registrations are capped per address per hour; these classes share a test context, so move each
        // finished test's registrations out of that window, or the whole suite's registrations count against one hour.
        jdbcTemplate.update("UPDATE mcp_clients SET created_at = DATEADD('HOUR', -2, created_at)");
        setting("mcp.guest_enabled", "false");
        setting("mcp.member_enabled", "false");
        setting("mcp.member_write_enabled", "false");
        setting("mcp.member_write_rate_limits", "");
        setting("mcp.guest_rate_limits", "");
        setting("mcp.member_rate_limits", "");
        setting("mcp.rate_block_minutes", "10");
        setting("mcp.content_max_chars", "4000");
        setting("mcp.comment_max", "30");
        setting("mcp.allowed_app_hosts", "");
        setting("mcp.blocked_app_hosts", "");
        setting("mcp.member_write_app_hosts", "claude.ai\nclaude.com\nchatgpt.com");
    }

    protected void setting(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    protected void open() {
        setting("mcp.guest_enabled", "true");
        setting("mcp.member_enabled", "true");
    }

    /** A JSON-RPC message posted to an MCP address, with a bearer token when one is given and extra headers. */
    protected HttpResponse<String> post(String path, String token, String body, String... headers) throws Exception {
        var request = request(path).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        for (int i = 0; i < headers.length; i += 2) {
            request.header(headers[i], headers[i + 1]);
        }
        return send(request);
    }

    /** A request of the older revisions: no {@code _meta}, no headers. */
    protected HttpResponse<String> legacy(String path, String token, String method, String params) throws Exception {
        return post(path, token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}",
                "MCP-Protocol-Version", "2025-11-25");
    }

    /** A request of the current revision with the protocol version in {@code _meta} and the matching headers. */
    protected HttpResponse<String> modern(String path, String token, String method, String toolName, String arguments)
            throws Exception {
        var params = new StringBuilder("{\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"" + McpServer.LATEST + "\"}");
        if (toolName != null) {
            params.append(",\"name\":\"").append(toolName).append("\",\"arguments\":").append(arguments);
        }
        params.append('}');
        var body = "{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"" + method + "\",\"params\":" + params + "}";
        return toolName == null
                ? post(path, token, body, "MCP-Protocol-Version", McpServer.LATEST, "Mcp-Method", method)
                : post(path, token, body, "MCP-Protocol-Version", McpServer.LATEST, "Mcp-Method", method, "Mcp-Name", toolName);
    }

    /** A tool's answer (the JSON in its text content); fails unless it answered without an error. */
    protected String tool(String path, String token, String name, String arguments) throws Exception {
        var response = modern(path, token, "tools/call", name, arguments);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(response.body(), "$.result.isError")).as(response.body()).isFalse();
        return JsonPath.read(response.body(), "$.result.content[0].text");
    }

    /** A tool's refusal message; fails unless the tool answered with an error. */
    protected String toolError(String path, String token, String name, String arguments) throws Exception {
        var response = modern(path, token, "tools/call", name, arguments);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(response.body(), "$.result.isError")).as(response.body()).isTrue();
        return JsonPath.read(response.body(), "$.result.content[0].text");
    }

    // OAuth, as an AI app does it

    protected String register(String name) throws Exception {
        return register(name, REDIRECT);
    }

    protected String register(String name, String... redirects) throws Exception {
        var response = send(request("/oauth/register").header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString("{\"client_name\":\"" + name + "\",\"redirect_uris\":[\""
                        + String.join("\",\"", redirects) + "\"],\"token_endpoint_auth_method\":\"none\"}")));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.read(response.body(), "$.client_id");
    }

    protected static String verifier() {
        return (UUID.randomUUID() + "-" + UUID.randomUUID()).replace("-", "");
    }

    protected static String challenge(String verifier) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    protected static String authorizePath(String clientId, String challenge, String state) {
        return "/oauth/authorize?response_type=code&client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                + "&redirect_uri="
                + URLEncoder.encode(REDIRECT, StandardCharsets.UTF_8) + "&code_challenge=" + challenge
                + "&code_challenge_method=S256&state=" + state;
    }

    /** The signed-in member answers the consent page; returns where the app is sent back to. */
    protected String decide(HttpClient member, String clientId, String challenge, String decision) throws Exception {
        return decide(member, clientId, challenge, decision, false);
    }

    /** {@link #decide} with "새 글과 댓글도 쓰게 하기" ticked or not. */
    protected String decide(HttpClient member, String clientId, String challenge, String decision, boolean write) throws Exception {
        var fields = new LinkedHashMap<String, String>();
        fields.put("client_id", clientId);
        fields.put("redirect_uri", REDIRECT);
        fields.put("code_challenge", challenge);
        fields.put("state", "s1");
        fields.put("decision", decision);
        if (write) {
            fields.put("write", "true");
        }
        var answer = submitForm(member, authorizePath(clientId, challenge, "s1"), "/oauth/authorize", fields);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        var matcher = RETURN_URL.matcher(answer.body());
        assertThat(matcher.find()).as(answer.body()).isTrue();
        return matcher.group(1).replace("&amp;", "&");
    }

    protected static String query(String url, String name) {
        var matcher = Pattern.compile("[?&]" + name + "=([^&]+)").matcher(url);
        return matcher.find() ? java.net.URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8) : null;
    }

    protected HttpResponse<String> token(Map<String, String> fields) throws Exception {
        var body = new StringJoiner("&");
        fields.forEach((key, value) -> body.add(key + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8)));
        return send(request("/oauth/token").header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())));
    }

    /** The whole connection: register, sign in, allow, exchange the code; returns the token answer. */
    protected HttpResponse<String> connect(String username, String appName) throws Exception {
        return connect(username, appName, false);
    }

    protected HttpResponse<String> connect(String username, String appName, boolean write) throws Exception {
        var clientId = register(appName);
        var verifier = verifier();
        var challenge = challenge(verifier);
        var back = decide(member(username), clientId, challenge, "allow", write);
        var fields = new LinkedHashMap<String, String>();
        fields.put("grant_type", "authorization_code");
        fields.put("client_id", clientId);
        fields.put("code", query(back, "code"));
        fields.put("code_verifier", verifier);
        fields.put("redirect_uri", REDIRECT);
        return token(fields);
    }

    protected String accessToken(String username, String appName) throws Exception {
        var answer = connect(username, appName);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return JsonPath.read(answer.body(), "$.access_token");
    }
}
