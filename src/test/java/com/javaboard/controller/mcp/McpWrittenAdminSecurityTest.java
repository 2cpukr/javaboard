package com.javaboard.controller.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AI로 쓴 글·댓글: an administrator finds what AI apps wrote by app, member and day, and deletes the ones picked, only
 * what an app wrote and only on boards they manage. Usernames start with "mcpw-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpWrittenAdminSecurityTest extends McpTestSupport {

    private static final String PAGE = "/admin/mcp/written";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board board;
    private Board other;
    private long byHand;
    private String token;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("mcpw-hana", "엠씨찾는하나", "mcpw-other", "엠씨남이"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mcpw-super", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN)));
        var limited = userRepository.save(new User("mcpw-limited", passwordEncoder.encode(PASSWORD)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(limited, AdminRole.ADMIN)));
        var viewer = adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mcpw-viewer", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "mcp", AclPermission.READ,
                AclSubjectType.ADMIN, String.valueOf(viewer.getId())));
        var group = openGroup("mcpw_group", "엠씨피 찾기 그룹");
        board = board(group, "mcpw_free", "엠씨피 찾기", true);
        other = board(group, "mcpw_other", "엠씨피 남의 게시판", true);
        grantDefaults("BOARD", other.getId());
        allow("BOARD", other.getId(), AclPermission.MANAGE, AclSubjectType.USER, String.valueOf(limited.getId()));
        transactionTemplate.executeWithoutResult(status -> {
            entityManager.find(Board.class, board.getId()).changeMcpWritable(true);
            entityManager.find(Board.class, other.getId()).changeMcpWritable(true);
        });
        directory.forget();
        byHand = write(member("mcpw-hana"), board, "손으로 쓴 글", "본문");
        open();
        setting("mcp.member_write_enabled", "true");
        setting("mcp.member_write_app_hosts", "");
        token = JsonPath.read(connect("mcpw-hana", "찾는 앱", true).body(), "$.access_token");
    }

    private void on() {
        open();
        setting("mcp.member_write_enabled", "true");
        setting("mcp.member_write_app_hosts", "");
        setting("mcp.member_write_rate_limits", "1분 50");
    }

    private long written(Board on, String title) throws Exception {
        on();
        return ((Number) JsonPath.read(tool(MEMBER, token, "write_post", "{\"board\":\"" + on.getCode() + "\",\"title\":\""
                + title + "\",\"text\":\"앱이 쓴 본문\"}"), "$.id")).longValue();
    }

    private String list(String username, String query) throws Exception {
        var answer = send(request(PAGE + query, username, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return answer.body();
    }

    private HttpResponse<String> delete(String username, boolean comments, long... ids) throws Exception {
        return sendJson("POST", "/api/admin/mcp/written/delete", username, PASSWORD,
                "{\"comments\":" + comments + ",\"ids\":" + java.util.Arrays.toString(ids) + "}");
    }

    private boolean stands(long id) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Integer.class, id) > 0;
    }

    @Test
    void onlyWhatAnAppWroteIsListedAndNarrowed() throws Exception {
        written(board, "앱이 찾게 할 글");
        var app = jdbcTemplate.queryForObject("SELECT MIN(id) FROM mcp_clients WHERE client_name = '찾는 앱'", Long.class);
        var page = list("mcpw-super", "");
        assertThat(page).contains("앱이 찾게 할 글", "찾는 앱", "ai.example.com").doesNotContain("손으로 쓴 글", "엠씨찾는하나");
        assertThat(list("mcpw-super", "?app=" + app + "&member=mcpw-hana&board=" + board.getId())).contains("앱이 찾게 할 글");
        assertThat(list("mcpw-super", "?member=mcpw-other")).doesNotContain("앱이 찾게 할 글");
        assertThat(list("mcpw-super", "?to=2020-01-01")).doesNotContain("앱이 찾게 할 글");
        assertThat(list("mcpw-super", "?from=2020-01-01")).contains("앱이 찾게 할 글");
    }

    @Test
    void thePickedPostsGoAndTheOnesWithRepliesOrByHandStay() throws Exception {
        long plain = written(board, "지울 글");
        long answered = written(board, "답글 달린 글");
        reply(member("mcpw-other"), board, answered, "손으로 단 답글");
        var answer = delete("mcpw-super", false, plain, answered, byHand);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(answer.body(), "$.deleted")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(answer.body(), "$.kept")).isEqualTo(1);
        assertThat(answer.body()).contains("답글이 달린 글은");
        assertThat(stands(plain)).isFalse();
        assertThat(stands(answered)).isTrue();
        assertThat(stands(byHand)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM board_audit_logs WHERE action = 'ARTICLE_DELETE' "
                + "AND target_id = ? AND detail LIKE '%moderated=true%'", Integer.class, String.valueOf(plain))).isEqualTo(1);
    }

    @Test
    void aCommentIsFoundAndDeleted() throws Exception {
        on();
        long comment = ((Number) JsonPath.read(tool(MEMBER, token, "write_comment",
                "{\"board\":\"mcpw_free\",\"id\":" + byHand + ",\"text\":\"앱이 단 찾을 댓글\"}"), "$.comment")).longValue();
        assertThat(list("mcpw-super", "?type=comments")).contains("앱이 단 찾을 댓글", "손으로 쓴 글", "?c=" + comment);
        assertThat(delete("mcpw-super", true, comment).body()).contains("\"deleted\":1");
        assertThat(list("mcpw-super", "?type=comments")).doesNotContain("앱이 단 찾을 댓글");
    }

    @Test
    void anAdministratorOnlyReachesTheBoardsTheyManage() throws Exception {
        long mine = written(other, "맡은 게시판의 글");
        long theirs = written(board, "안 맡은 게시판의 글");
        assertThat(list("mcpw-limited", "")).contains("맡은 게시판의 글").doesNotContain("안 맡은 게시판의 글");
        assertThat((Integer) JsonPath.read(delete("mcpw-limited", false, mine, theirs).body(), "$.deleted")).isEqualTo(1);
        assertThat(stands(theirs)).isTrue();
        // Who may only look at the MCP menu deletes nothing.
        assertThat(delete("mcpw-viewer", false, theirs).statusCode()).isEqualTo(403);
        assertThat(stands(theirs)).isTrue();
        var personal = sendJson("POST", "/api/admin/mcp/written/articles/" + theirs + "/personal", "mcpw-limited",
                PASSWORD, "{}");
        assertThat(personal.statusCode()).isEqualTo(404);
        var whole = sendJson("POST", "/api/admin/mcp/written/articles/" + theirs + "/personal", "mcpw-super",
                PASSWORD, "{}");
        assertThat(whole.body()).contains("엠씨찾는하나");
    }

    private HttpResponse<String> deleteFound(String username, String filter, long below) throws Exception {
        return sendJson("POST", "/api/admin/mcp/written/delete-found", username, PASSWORD,
                "{\"filter\":" + filter + ",\"below\":" + below + "}");
    }

    @Test
    void everythingFoundGoesAndNothingElse() throws Exception {
        var app = jdbcTemplate.queryForObject("SELECT MIN(id) FROM mcp_clients WHERE client_name = '찾는 앱'", Long.class);
        var emptied = board(openGroup("mcpw_all_group", "엠씨피 모두 그룹"), "mcpw_all", "엠씨피 모두", true);
        transactionTemplate.executeWithoutResult(status ->
                entityManager.find(Board.class, emptied.getId()).changeMcpWritable(true));
        directory.forget();
        long first = written(emptied, "모두 지울 글 1");
        long answered = written(emptied, "모두 지울 글 2");
        reply(member("mcpw-other"), emptied, answered, "남길 답글");
        long later = written(emptied, "화면을 연 뒤의 글");
        long elsewhere = written(board, "다른 게시판 글");
        long mine = write(member("mcpw-hana"), emptied, "손으로 쓴 다른 글", "본문");
        var filter = "{\"comments\":false,\"app\":" + app + ",\"board\":" + emptied.getId() + "}";

        assertThat(list("mcpw-super", "?board=" + emptied.getId())).contains("id=\"written-found\"", "data-newest=\"" + later + "\"");
        assertThat(list("mcpw-super", "")).doesNotContain("id=\"written-found\"");
        assertThat(deleteFound("mcpw-super", "{\"comments\":false}", Long.MAX_VALUE).statusCode()).as("no condition").isEqualTo(400);
        assertThat(deleteFound("mcpw-viewer", filter, later).statusCode()).as("may only look").isEqualTo(403);
        assertThat(deleteFound("mcpw-limited", filter, later).body()).as("not a board of theirs").contains("\"deleted\":0");
        assertThat(deleteFound("mcpw-super", "{\"comments\":false,\"app\":999999999}", Long.MAX_VALUE).body())
                .as("an app that is gone").contains("\"deleted\":0");
        assertThat(deleteFound("mcpw-super", "{\"comments\":false,\"member\":\"mcpw-nobody\"}", Long.MAX_VALUE).body())
                .contains("\"deleted\":0");
        assertThat(stands(first)).isTrue();

        var answer = deleteFound("mcpw-super", filter, later);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(answer.body(), "$.result.deleted")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(answer.body(), "$.result.kept")).isEqualTo(1);
        assertThat((Object) JsonPath.read(answer.body(), "$.below")).isNull();
        assertThat(stands(first)).isFalse();
        for (long left : new long[]{answered, later, elsewhere, mine}) {
            assertThat(stands(left)).isTrue();
        }
    }
}
