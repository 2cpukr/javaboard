package com.javaboard.controller.mcp;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The members' MCP address and its OAuth sign-in: metadata, app registration, the consent page (after signing in),
 * PKCE, refresh, the member's own tools, keeping app and AI tokens apart, and ending a connection from 마이페이지 or
 * by a new password. Usernames start with "mcpm-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpMemberTest extends McpTestSupport {

    @org.springframework.beans.factory.annotation.Autowired
    private com.javaboard.repository.mcp.McpClientRepository mcpClients;

    @org.springframework.beans.factory.annotation.Autowired
    private SecurityAuditLogRepository securityLogs;


    private static final Pattern APP_ID = Pattern.compile("/my/ai/apps/(\\d+)/delete");

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("mcpm-reader", "엠씨피회원", "mcpm-other", "엠씨피다른", "mcpm-pass", "엠씨피비번",
                "mcpm-told", "엠씨피알림", "mcpm-hider", "엠씨피감춤", "mcpm-admin", "엠씨피관리자", "mcpm-becomes", "엠씨피승격"));
        var board = board(openGroup("mcpm_group", "엠씨피 회원 그룹"), "mcpm_board", "엠씨피 회원 게시판", true);
        write(member("mcpm-reader"), board, "회원 엠씨피 내 글", "회원 본문");
    }

    @Test
    void theMetadataPointsAiAppsToTheSignIn() throws Exception {
        open();
        var resource = send(request("/.well-known/oauth-protected-resource/mcp/member").GET());
        assertThat(resource.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(resource.body(), "$.resource")).endsWith("/mcp/member");
        var server = send(request("/.well-known/oauth-authorization-server").GET());
        assertThat(server.statusCode()).isEqualTo(200);
        List<String> methods = JsonPath.read(server.body(), "$.code_challenge_methods_supported");
        assertThat(methods).containsExactly("S256");
        assertThat((String) JsonPath.read(server.body(), "$.registration_endpoint")).endsWith("/oauth/register");

        var anonymous = legacy(MEMBER, null, "initialize", "{}");
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(anonymous.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE).orElseThrow())
                .contains("resource_metadata=").contains("/.well-known/oauth-protected-resource/mcp/member");
    }

    @Test
    void onlyHttpsOrLocalRedirectsMayRegister() throws Exception {
        open();
        var refused = send(request("/oauth/register").header(HttpHeaders.CONTENT_TYPE, "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                        "{\"client_name\":\"나쁜 앱\",\"redirect_uris\":[\"http://ai.example.com/cb\"]}")));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat((String) JsonPath.read(refused.body(), "$.error")).isEqualTo("invalid_redirect_uri");
    }

    @Test
    void aVisitorSignsInFirstAndComesBackToTheConsentPage() throws Exception {
        open();
        var clientId = register("돌아오는 앱");
        var browser = browser();
        var path = authorizePath(clientId, challenge(verifier()), "back");
        assertThat(location(get(browser, path))).startsWith("/login");
        assertThat(loginRedirect(browser, "mcpm-other", PASSWORD)).startsWith("/oauth/authorize?");
        assertThat(page(browser, path)).contains("돌아오는 앱").contains("id=\"mcp-allow\"");
    }

    @Test
    void administratorsMayLimitWhichAppsMembersConnect() throws Exception {
        open();
        var clientId = register("가려진 앱");
        var browser = member("mcpm-other");
        var path = authorizePath(clientId, challenge(verifier()), "s1");
        setting("mcp.allowed_app_hosts", "claude.ai");
        assertThat(get(browser, path).statusCode()).isEqualTo(403);
        setting("mcp.allowed_app_hosts", "claude.ai\nexample.com");
        assertThat(page(browser, path)).contains("가려진 앱");
    }

    @Test
    void aBlockedAppCannotConnectAndAConnectedOneIsStoppedAtOnce() throws Exception {
        open();
        var answer = connect("mcpm-other", "막힐 앱");
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        String token = JsonPath.read(answer.body(), "$.access_token");
        String refresh = JsonPath.read(answer.body(), "$.refresh_token");
        var clientId = mcpClients.findAll().stream().filter(app -> app.getClientName().equals("막힐 앱"))
                .findFirst().orElseThrow().getClientId();
        assertThat(tool(MEMBER, token, "list_boards", "{}")).isNotEmpty();

        setting("mcp.allowed_app_hosts", "example.com");
        setting("mcp.blocked_app_hosts", "ai.example.com");
        var call = post(MEMBER, token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertThat(call.statusCode()).as("a connected app, on its next call").isEqualTo(403);
        assertThat(call.body()).contains("막았습니다");
        var refreshed = token(Map.of("grant_type", "refresh_token", "client_id", clientId, "refresh_token", refresh));
        assertThat(refreshed.statusCode()).isEqualTo(400);
        assertThat(refreshed.body()).contains("unauthorized_client");
        assertThat(get(member("mcpm-other"), authorizePath(register("다른 이름 같은 주소"), challenge(verifier()), "s1")).statusCode())
                .as("blocked wins over allowed").isEqualTo(403);

        setting("mcp.blocked_app_hosts", "other.example.org");
        assertThat(post(MEMBER, token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}").statusCode())
                .as("unblocked again").isEqualTo(200);
    }

    @Test
    void anAdministratorAccountCannotConnectAnAiApp() throws Exception {
        members().appoint("mcpm-admin", AdminRole.ADMIN);
        open();
        // Member MCP is for ordinary members only; the consent page refuses an administrator account (here an appointed
        // administrator who is also a member) outright.
        assertThat(get(member("mcpm-admin"), authorizePath(register("관리자 앱"), challenge(verifier()), "s1")).statusCode())
                .as("an administrator opening the AI app consent page").isEqualTo(403);
    }

    @Test
    void aMemberMadeAnAdministratorAfterConnectingLosesMemberMcp() throws Exception {
        open();
        var answer = connect("mcpm-becomes", "승격 앱");
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        String token = JsonPath.read(answer.body(), "$.access_token");
        assertThat(tool(MEMBER, token, "list_boards", "{}")).as("an ordinary member's connected app").isNotEmpty();

        // The member is made an administrator after connecting; the AI app token keeps mapping to the user, so every
        // call is checked and refused from now on.
        members().appoint("mcpm-becomes", AdminRole.ADMIN);
        var call = post(MEMBER, token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertThat(call.statusCode()).as("once the member is an administrator").isEqualTo(403);
        assertThat(call.body()).contains("관리자 계정");
    }

    @Test
    void aRefusedAiAppTokenIsNotedInTheSecurityLogWithoutTheToken() throws Exception {
        open();
        String badToken = "not-a-real-token-value-9c3f";
        long before = securityLogs.countByActionAndCreatedAtGreaterThanEqual(AuditAction.ACCESS_DENIED.name(), Instant.EPOCH);
        var call = post(MEMBER, badToken, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertThat(call.statusCode()).as("a bad AI app token").isEqualTo(401);

        var rows = securityLogs.findAll(Sort.by(Sort.Direction.DESC, "id"));
        var latest = rows.getFirst();
        assertThat(latest.getAction()).isEqualTo(AuditAction.ACCESS_DENIED.name());
        assertThat(latest.getPath()).isEqualTo("/mcp/member");
        assertThat(latest.getDetail()).as("marked as an MCP token refusal").isEqualTo("MCP_INVALID_TOKEN");
        assertThat(securityLogs.countByActionAndCreatedAtGreaterThanEqual(AuditAction.ACCESS_DENIED.name(), Instant.EPOCH))
                .as("one refusal, one row (bounded by the per-address cap)").isEqualTo(before + 1);
        // The token value is never stored in any security-log field.
        assertThat(rows).allSatisfy(row -> {
            assertThat(String.valueOf(row.getPath())).doesNotContain(badToken);
            assertThat(String.valueOf(row.getDetail())).doesNotContain(badToken);
        });
    }

    @Test
    void aBlockedAiAppIsNotedInTheSecurityLog() throws Exception {
        open();
        var answer = connect("mcpm-other", "로그 막힐 앱");
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        String token = JsonPath.read(answer.body(), "$.access_token");

        setting("mcp.blocked_app_hosts", "ai.example.com");
        long before = securityLogs.countByActionAndCreatedAtGreaterThanEqual(AuditAction.ACCESS_DENIED.name(), Instant.EPOCH);
        var call = post(MEMBER, token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertThat(call.statusCode()).as("a blocked AI app").isEqualTo(403);

        var latest = securityLogs.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
        assertThat(latest.getAction()).isEqualTo(AuditAction.ACCESS_DENIED.name());
        assertThat(latest.getPath()).isEqualTo("/mcp/member");
        assertThat(latest.getDetail()).isEqualTo("MCP_BLOCKED_APP");
        assertThat(securityLogs.countByActionAndCreatedAtGreaterThanEqual(AuditAction.ACCESS_DENIED.name(), Instant.EPOCH))
                .isEqualTo(before + 1);
    }

    @Test
    void denyingSendsTheAppBackWithAnError() throws Exception {
        open();
        var clientId = register("거절 앱");
        var back = decide(member("mcpm-other"), clientId, challenge(verifier()), "deny");
        assertThat(back).startsWith(REDIRECT);
        assertThat(query(back, "error")).isEqualTo("access_denied");
        assertThat(query(back, "state")).isEqualTo("s1");
        assertThat(query(back, "iss")).isNotNull();
        assertThat(query(back, "code")).isNull();
    }

    @Test
    void aConnectedAppReadsAsTheMemberWithItsOwnTools() throws Exception {
        open();
        var answer = connect("mcpm-reader", "읽는 앱");
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        assertThat(answer.headers().firstValue(HttpHeaders.CACHE_CONTROL).orElse("")).contains("no-store");
        String token = JsonPath.read(answer.body(), "$.access_token");
        assertThat(lastAudit("MEMBER_MCP_CONNECT").get("detail").toString()).endsWith("app=읽는 앱");
        assertThat(jdbcTemplate.queryForObject("SELECT summary FROM notifications WHERE notification_type = 'AI_APP' "
                + "AND user_id = ? ORDER BY id DESC LIMIT 1", String.class, Long.valueOf(userId("mcpm-reader"))))
                .as("the member is told an AI app was connected").isEqualTo("읽는 앱");

        var tools = modern(MEMBER, token, "tools/list", null, null);
        List<String> names = JsonPath.read(tools.body(), "$.result.tools[*].name");
        assertThat(names).contains("my_posts", "my_notifications", "read_post");
        assertThat((String) JsonPath.read(tools.body(), "$.result.cacheScope")).isEqualTo("private");
        assertThat(tool(MEMBER, token, "my_posts", "{}")).contains("회원 엠씨피 내 글");
        assertThat(tool(MEMBER, token, "my_notifications", "{}")).contains("\"notifications\"");

        // A new pair for the refresh token; the old refresh token is used up.
        var fields = new LinkedHashMap<String, String>();
        fields.put("grant_type", "refresh_token");
        fields.put("client_id", lastClientId);
        fields.put("refresh_token", JsonPath.read(answer.body(), "$.refresh_token"));
        var refreshed = token(fields);
        assertThat(refreshed.statusCode()).as(refreshed.body()).isEqualTo(200);
        assertThat(token(fields).statusCode()).isEqualTo(400);
        String fresh = JsonPath.read(refreshed.body(), "$.access_token");
        assertThat(tool(MEMBER, fresh, "my_posts", "{}")).contains("회원 엠씨피 내 글");

        setting("mcp.member_enabled", "false");
        assertThat(modern(MEMBER, fresh, "tools/list", null, null).statusCode()).as("closed at once").isEqualTo(404);
    }

    /** The app {@link #register} registered last (the refresh needs its id). */
    private String lastClientId;

    @Override
    protected String register(String name) throws Exception {
        lastClientId = super.register(name);
        return lastClientId;
    }

    @Test
    void aCodeNeedsItsVerifierAndWorksOnce() throws Exception {
        open();
        var clientId = register("코드 앱");
        var verifier = verifier();
        var back = decide(member("mcpm-other"), clientId, challenge(verifier), "allow");
        var fields = new LinkedHashMap<String, String>();
        fields.put("grant_type", "authorization_code");
        fields.put("client_id", clientId);
        fields.put("code", query(back, "code"));
        fields.put("redirect_uri", REDIRECT);
        fields.put("code_verifier", verifier());
        var wrong = token(fields);
        assertThat(wrong.statusCode()).isEqualTo(400);
        assertThat((String) JsonPath.read(wrong.body(), "$.error")).isEqualTo("invalid_grant");
        fields.put("code_verifier", verifier);
        assertThat(token(fields).statusCode()).as("the code was used up by the wrong try").isEqualTo(400);
    }

    @Test
    void appTokensAndAiTokensDoNotMix() throws Exception {
        open();
        var appToken = appToken("mcpm-other", PASSWORD);
        assertThat(legacy(MEMBER, appToken, "initialize", "{}").statusCode()).isEqualTo(401);
        var aiToken = accessToken("mcpm-other", "섞이지 않는 앱");
        assertThat(appCall("GET", "/api/v1/me/profile", aiToken, null).statusCode()).isEqualTo(401);
        assertThat(legacy(MEMBER, aiToken, "initialize", "{}").statusCode()).isEqualTo(200);
    }

    @Test
    void membersSeeAndEndTheirConnectionsOnTheirPage() throws Exception {
        open();
        var token = accessToken("mcpm-other", "끊을 앱");
        var browser = member("mcpm-other");
        var page = page(browser, "/my/profile");
        assertThat(page).contains("끊을 앱").contains("id=\"ai-member-url\"").contains("/mcp/member</code>");
        var matcher = APP_ID.matcher(page.substring(page.indexOf("끊을 앱")));
        assertThat(matcher.find()).isTrue();
        var ended = submitForm(browser, "/my/profile", matcher.group(0), Map.of());
        assertThat(location(ended)).isEqualTo("/my/profile?edit=ai&aiDisconnected");
        assertThat(lastAudit("MEMBER_MCP_DISCONNECT").get("detail").toString()).endsWith("app=끊을 앱");
        assertThat(legacy(MEMBER, token, "initialize", "{}").statusCode()).isEqualTo(401);
        assertThat(page(browser, "/my/profile")).doesNotContain("끊을 앱");
    }

    @Test
    void aNewPasswordEndsEveryConnection() throws Exception {
        open();
        var token = accessToken("mcpm-pass", "비번 앱");
        assertThat(legacy(MEMBER, token, "initialize", "{}").statusCode()).isEqualTo(200);
        jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE username = 'mcpm-pass'",
                passwordEncoder.encode("Other!pass2"));
        assertThat(legacy(MEMBER, token, "initialize", "{}").statusCode()).isEqualTo(401);
    }

    @Test
    void notificationsQuoteOnlyWhatTheOtherToolsShow() throws Exception {
        open();
        var writer = member("mcpm-told");
        var hider = member("mcpm-hider");
        var group = openGroup("mcpm_told_group", "엠씨피 알림 그룹");
        var openBoard = board(group, "mcpm_told", "엠씨피 알림 게시판", true);
        var closedBoard = board(group, "mcpm_told_closed", "엠씨피 알림 닫힌", true);
        long onOpen = write(writer, openBoard, "알림 열린 글", "본문");
        long onClosed = write(writer, closedBoard, "알림 닫힌 글", "본문");
        long hidersPost = write(hider, openBoard, "알림 숨긴 회원 글", "본문");
        comment(hider, "mcpm_told", onOpen, Map.of("content", "알림 숨긴 댓글"));
        comment(member("mcpm-other"), "mcpm_told", onOpen, Map.of("content", "알림 보이는 댓글"));
        comment(member("mcpm-other"), "mcpm_told_closed", onClosed, Map.of("content", "알림 닫힌 댓글"));
        comment(writer, "mcpm_told", hidersPost, Map.of("content", "알림 내 댓글"));
        comment(member("mcpm-other"), "mcpm_told", hidersPost, Map.of("content", "알림 달린 답글", "parentId",
                jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, hidersPost)));
        var token = accessToken("mcpm-told", "알림 앱");
        assertThat(tool(MEMBER, token, "my_notifications", "{}")).contains("알림 숨긴 댓글", "알림 닫힌 댓글", "알림 닫힌 글",
                "알림 숨긴 회원 글", "알림 달린 답글");

        transactionTemplate.executeWithoutResult(status ->
                entityManager.find(Board.class, closedBoard.getId()).changeMcpOpen(false));
        directory.forget();
        submitForm(hider, "/my/profile", "/my/ai", Map.of("hide", "true"));
        try {
            var told = tool(MEMBER, token, "my_notifications", "{}");
            assertThat(told).contains("알림 열린 글", "알림 보이는 댓글", "AI 제외 댓글", "알림 달린 답글", "알림 앱")
                    .doesNotContain("알림 숨긴 댓글", "알림 닫힌 댓글", "알림 닫힌 글", "알림 숨긴 회원 글");
            assertThat(page(writer, "/notifications")).as("the web is not affected")
                    .contains("알림 숨긴 댓글", "알림 닫힌 댓글", "알림 닫힌 글");
        } finally {
            submitForm(hider, "/my/profile", "/my/ai", Map.of());
        }
    }

    private void comment(HttpClient writer, String board, long post, Map<String, Object> fields) throws Exception {
        var path = "/boards/" + board + "/" + post;
        submitForm(writer, path, path + "/comments", fields);
    }

    @Test
    void theAppShowsAndEndsConnectionsToo() throws Exception {
        var app = appToken("mcpm-other", PASSWORD);
        assertThat(appCall("GET", "/api/v1/me/ai", app, null).statusCode()).as("closed to everyone").isEqualTo(404);
        open();
        var aiToken = accessToken("mcpm-other", "앱에서 끊을 앱");
        var card = appCall("GET", "/api/v1/me/ai", app, null).body();
        assertThat((String) JsonPath.read(card, "$.memberUrl")).endsWith("/mcp/member");
        assertThat((Boolean) JsonPath.read(card, "$.hidden")).isFalse();
        List<Integer> ids = JsonPath.read(card, "$.connected[?(@.name == '앱에서 끊을 앱')].id");
        assertThat(ids).hasSize(1);

        var stranger = appToken("mcpm-reader", PASSWORD);
        assertThat(appCall("DELETE", "/api/v1/me/ai/apps/" + ids.getFirst(), stranger, null).statusCode())
                .as("another member's").isEqualTo(404);
        assertThat(appCall("DELETE", "/api/v1/me/ai/apps/" + ids.getFirst(), app, null).statusCode()).isEqualTo(204);
        assertThat(post(MEMBER, aiToken, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}").statusCode()).isEqualTo(401);

        assertThat(appCall("PUT", "/api/v1/me/ai", app, "{}").statusCode()).as("nothing said").isEqualTo(400);
        assertThat(appCall("PUT", "/api/v1/me/ai", app, "{\"hide\":true}").statusCode()).isEqualTo(204);
        assertThat((Boolean) JsonPath.read(appCall("GET", "/api/v1/me/ai", app, null).body(), "$.hidden")).isTrue();
        assertThat(appCall("PUT", "/api/v1/me/ai", app, "{\"hide\":false}").statusCode()).isEqualTo(204);
    }
}
