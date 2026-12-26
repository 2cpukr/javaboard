package com.javaboard.controller.mcp;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The administrators' MCP screen: whether the addresses are open, the board switches (saved, audited, applied at once)
 * and a month of calls by member, visitor address (masked, with a button to block it) and board. Usernames start with "mcpa-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpAdminTest extends McpTestSupport {

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private SiteSettingRepository siteSettings;

    private Board board;
    private long post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("mcpa-reader", "엠씨피통계회원"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mcpa-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        board = board(openGroup("mcpa_group", "엠씨피 관리 그룹"), "mcpa_board", "엠씨피 관리 게시판", true);
        post = write(member("mcpa-reader"), board, "통계 글", "통계 본문");
    }

    private String adminPage(String path) throws Exception {
        var response = send(request(path, "mcpa-admin", PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    @Test
    void theScreenShowsWhetherTheAddressesAreOpen() throws Exception {
        assertThat(adminPage("/admin/mcp")).contains("id=\"mcp-guest-state\"").contains(">닫힘<")
                .contains("/mcp/guest").contains("/mcp/member").contains("엠씨피 관리 게시판");
        setting("mcp.guest_enabled", "true");
        assertThat(adminPage("/admin/mcp")).contains(">열림<");
    }

    /** The boxes lead to the settings screen's MCP tab, for a super administrator: only they see those settings. */
    @Test
    void theAddressesLeadToTheirSettings() throws Exception {
        var tab = "/admin/settings#tab-" + siteSettings.findById("mcp.guest_enabled").orElseThrow().getGroupId();
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mcpa-super", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        var own = send(request("/admin/mcp", "mcpa-super", PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(own.body().split(java.util.regex.Pattern.quote("href=\"" + tab + "\""), -1))
                .as("both boxes and the description").hasSize(4);

        var limited = adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mcpa-only", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "mcp", AclPermission.READ,
                AclSubjectType.ADMIN, String.valueOf(limited.getId())));
        var page = send(request("/admin/mcp", "mcpa-only", PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("id=\"mcp-guest-state\"").doesNotContain("mcp-settings-link");
        assertThat(adminPage("/admin/mcp")).as("every menu, but not a super administrator").doesNotContain("mcp-settings-link");
    }

    @Test
    void theDashboardShowsWhoIsOnTheSiteAndUsingMcpNow() throws Exception {
        open();
        tool(GUEST, null, "list_boards", "{}");
        setting("mcp.member_enabled", "false");
        var dashboard = adminPage("/admin/dashboard");
        assertThat(dashboard).contains("id=\"stat-online\"").contains("지금 접속").contains("id=\"stat-mcp\"");
        assertThat(dashboard).contains("AI 연결 (MCP)").doesNotContain("지금 MCP 사용 중");
        assertThat(Integer.parseInt(between(dashboard, "id=\"stat-mcp-visitors\">", "<")))
                .as("the open visitors address counts its callers").isGreaterThanOrEqualTo(1);
        assertThat(dashboard).as("the closed members address shows no count")
                .contains("id=\"stat-mcp-members-state\"").doesNotContain("id=\"stat-mcp-members\"");
        assertThat(Integer.parseInt(between(adminPage("/admin/mcp"),
                "id=\"mcp-active-addresses\" class=\"text-lg text-slate-900\">", "<"))).isGreaterThanOrEqualTo(1);
    }

    private static String between(String text, String start, String end) {
        int from = text.indexOf(start) + start.length();
        return text.substring(from, text.indexOf(end, from)).trim();
    }

    @Test
    void closingABoardToAiAppsAppliesAtOnce() throws Exception {
        open();
        assertThat(tool(GUEST, null, "list_posts", "{\"board\":\"mcpa_board\"}")).contains("통계 글");
        var others = directory.all().stream().filter(entry -> entry.mcpOpen() && !entry.id().equals(board.getId()))
                .map(entry -> String.valueOf(entry.id())).toList();
        var saved = sendJson("PUT", "/api/admin/mcp/boards", "mcpa-admin", PASSWORD,
                "{\"open\":[" + String.join(",", others) + "],\"writable\":[" + board.getId() + "]}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        List<Boolean> states = JsonPath.read(saved.body(), "$[?(@.id == " + board.getId() + ")].mcpOpen");
        assertThat(states).containsExactly(false);
        List<Boolean> writable = JsonPath.read(saved.body(), "$[?(@.id == " + board.getId() + ")].mcpWritable");
        assertThat(writable).as("writing needs reading").containsExactly(false);
        assertThat(lastAudit("MCP_BOARDS_UPDATE").get("detail").toString()).contains("closed=");
        try {
            assertThat(toolError(GUEST, null, "list_posts", "{\"board\":\"mcpa_board\"}")).contains("AI");
            assertThat(adminPage("/admin/mcp")).doesNotContain("id=\"mcp-board-" + board.getId() + "\" value=\""
                    + board.getId() + "\" checked");
        } finally {
            var all = directory.all().stream().map(entry -> String.valueOf(entry.id())).toList();
            assertThat(sendJson("PUT", "/api/admin/mcp/boards", "mcpa-admin", PASSWORD,
                    "{\"open\":[" + String.join(",", all) + "],\"writable\":[]}").statusCode()).isEqualTo(200);
        }
        assertThat(tool(GUEST, null, "list_posts", "{\"board\":\"mcpa_board\"}")).contains("통계 글");
    }

    @Test
    void unknownBoardsAreRefused() throws Exception {
        var refused = sendJson("PUT", "/api/admin/mcp/boards", "mcpa-admin", PASSWORD, "{\"open\":[987654321],\"writable\":[]}");
        assertThat(refused.statusCode()).isEqualTo(400);
    }

    @Test
    void aMonthOfCallsByMemberAddressAndBoard() throws Exception {
        open();
        tool(GUEST, null, "read_post", "{\"board\":\"mcpa_board\",\"id\":" + post + "}");
        var token = accessToken("mcpa-reader", "통계 앱");
        tool(MEMBER, token, "read_post", "{\"board\":\"mcpa_board\",\"id\":" + post + "}");
        tool(MEMBER, token, "list_boards", "{}");
        usageCounter.flush();
        var page = adminPage("/admin/mcp");
        assertThat(page).contains("엠******").contains("127.0.0.*").doesNotContain("엠씨피통계회원", "127.0.0.1").contains("엠씨피 관리 그룹 › 엠씨피 관리 게시판")
                .contains("게시판 없음").contains("data-menu=\"mcp\"");
        assertThat(adminPage("/admin/mcp?month=2001-01")).contains("이 달 회원 호출이 없습니다.");
    }

    @Test
    void administratorsEndAMembersAiAppConnection() throws Exception {
        open();
        var token = accessToken("mcpa-reader", "관리자가 끊을 앱");
        var page = adminPage("/admin/mcp");
        assertThat(page).contains("관리자가 끊을 앱");
        Long id = jdbcTemplate.queryForObject("SELECT id FROM app_sessions WHERE device_name = '관리자가 끊을 앱'", Long.class);
        var ended = sendJson("DELETE", "/api/admin/mcp/connections/" + id, "mcpa-admin", PASSWORD, "");
        assertThat(ended.statusCode()).as(ended.body()).isEqualTo(204);
        assertThat(lastAudit("MCP_CONNECTION_DELETE").get("detail").toString()).contains("관리자가 끊을 앱");
        assertThat(legacy(MEMBER, token, "initialize", "{}").statusCode()).isEqualTo(401);
        assertThat(sendJson("DELETE", "/api/admin/mcp/connections/" + id, "mcpa-admin", PASSWORD, "").statusCode())
                .isEqualTo(404);
    }
}
