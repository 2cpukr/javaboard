package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Handling reports (신고 처리): the status (미처리, 처리 완료, 조치 불필요, 보류) with who set it and when, for every
 * report of the same post or comment at once; administrators on the admin screen (filtered by status, 미처리 first),
 * a board's managers on their own board only. Usernames start with "rph-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReportHandlingTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board mine;
    private Board theirs;

    @BeforeAll
    void seed() {
        members(Map.of("rph-writer", "처리글쓴이", "rph-one", "처리신고1", "rph-two", "처리신고2",
                "rph-manager", "처리게시판지기", "rph-plain", "처리일반회원"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("rph-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("rph_group", "처리 그룹");
        mine = boardWithReports(group, "rph_mine");
        theirs = boardWithReports(group, "rph_theirs");
        allow("BOARD", mine.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("rph-manager"));
        grantDefaults("BOARD", mine.getId());
    }

    private Board boardWithReports(BoardGroup group, String code) {
        return boardRepository.save(new Board(group, code,
                new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true)));
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private void report(String username, Board board, long article) throws Exception {
        HttpClient client = member(username);
        submitForm(client, post(board, article), post(board, article) + "/report", Map.of("reason", "도배"));
    }

    private long reportId(String username, long article) {
        return jdbcTemplate.queryForObject("SELECT id FROM board_reports WHERE target_type = 'ARTICLE' AND target_id = ? "
                + "AND reporter_id = ?", Long.class, article, Long.valueOf(userId(username)));
    }

    private Map<String, Object> row(long reportId) {
        return jdbcTemplate.queryForMap("SELECT status, handled_by, handled_at FROM board_reports WHERE id = ?", reportId);
    }

    @Test
    void administratorsSetTheStatusOfEveryReportOfThePost() throws Exception {
        long article = write(member("rph-writer"), theirs, "관리자 처리 글", "본문");
        report("rph-one", theirs, article);
        report("rph-two", theirs, article);
        long first = reportId("rph-one", article);
        assertThat(row(first)).containsEntry("STATUS", "OPEN").containsEntry("HANDLED_BY", null);

        var admin = browser();
        login(admin, "rph-admin", PASSWORD);
        var open = page(admin, "/admin/reports?board=" + theirs.getId());
        assertThat(open).contains("관리자 처리 글", "report-status-tab", "aria-current=\"page\"", "미처리");

        var saved = sendJson("PUT", "/api/admin/reports/" + first + "/status", "rph-admin", PASSWORD, "{\"status\":\"DONE\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.reports", Integer.class)).isEqualTo(2);
        Long adminId = Long.valueOf(userId("rph-admin"));
        assertThat(row(first)).containsEntry("STATUS", "DONE").containsEntry("HANDLED_BY", adminId);
        assertThat(row(first).get("HANDLED_AT")).isNotNull();
        assertThat(row(reportId("rph-two", article))).containsEntry("STATUS", "DONE").containsEntry("HANDLED_BY", adminId);
        assertThat(lastAudit("REPORT_STATUS_UPDATE")).containsEntry("target_id", String.valueOf(first));

        // The default list is 미처리, so handled reports leave it; the 처리 완료 tab and 전체 show them with who and when.
        assertThat(page(admin, "/admin/reports?board=" + theirs.getId())).doesNotContain("관리자 처리 글");
        assertThat(page(admin, "/admin/reports?status=done&board=" + theirs.getId()))
                .contains("관리자 처리 글", "처리 완료", "관리자 · ");
        assertThat(page(admin, "/admin/reports?status=all&board=" + theirs.getId())).contains("관리자 처리 글");

        // A new report after handling starts 미처리; the old ones keep theirs.
        members(Map.of("rph-three", "처리신고3"));
        report("rph-three", theirs, article);
        assertThat(row(reportId("rph-three", article))).containsEntry("STATUS", "OPEN");
        assertThat(row(first)).containsEntry("STATUS", "DONE");

        assertThat(sendJson("PUT", "/api/admin/reports/" + first + "/status", "rph-admin", PASSWORD, "{\"status\":\"WRONG\"}")
                .statusCode()).isEqualTo(400);
        assertThat(sendJson("PUT", "/api/admin/reports/999999/status", "rph-admin", PASSWORD, "{\"status\":\"DONE\"}")
                .statusCode()).isEqualTo(404);
    }

    @Test
    void boardManagersHandleTheirOwnBoardOnly() throws Exception {
        long article = write(member("rph-writer"), mine, "게시판지기 처리 글", "본문");
        long other = write(member("rph-writer"), theirs, "남의 게시판 글", "본문");
        report("rph-one", mine, article);
        report("rph-one", theirs, other);
        long reportId = reportId("rph-one", article);
        long otherId = reportId("rph-one", other);

        var manager = member("rph-manager");
        assertThat(page(manager, "/boards/" + mine.getCode())).contains("board-reports-link", "신고 관리");
        assertThat(page(manager, "/boards/" + theirs.getCode())).doesNotContain("board-reports-link");
        var list = page(manager, "/boards/" + mine.getCode() + "/reports");
        assertThat(list).contains("게시판지기 처리 글", "처리신고1", "도배").doesNotContain("남의 게시판 글");

        var path = "/boards/" + mine.getCode() + "/reports";
        var done = submitForm(manager, path, path + "/" + reportId + "/status",
                Map.of("status", "ON_HOLD", "list", "open", "page", "1"));
        assertThat(location(done)).endsWith(path + "?status=open");
        assertThat(page(manager, location(done))).contains("신고 1건을 ", "(으)로 바꿨습니다.").doesNotContain("게시판지기 처리 글");
        assertThat(row(reportId)).containsEntry("STATUS", "ON_HOLD").containsEntry("HANDLED_BY", Long.valueOf(userId("rph-manager")));
        assertThat(lastAudit("REPORT_HANDLE")).containsEntry("target_id", String.valueOf(reportId))
                .containsEntry("board_id", mine.getId());
        assertThat(page(manager, path + "?status=on_hold")).contains("게시판지기 처리 글", "처리게시판지기 · ");

        // Another board's report, through this board or its own, is not theirs to handle.
        assertThat(submitForm(manager, path, path + "/" + otherId + "/status", Map.of("status", "DONE")).statusCode())
                .isEqualTo(404);
        var theirPath = "/boards/" + theirs.getCode() + "/reports";
        assertThat(get(manager, theirPath).statusCode()).isEqualTo(403);
        assertThat(submitForm(manager, path, theirPath + "/" + otherId + "/status", Map.of("status", "DONE")).statusCode())
                .isEqualTo(403);
        assertThat(row(otherId)).containsEntry("STATUS", "OPEN");

        var plain = member("rph-plain");
        assertThat(page(plain, "/boards/" + mine.getCode())).doesNotContain("board-reports-link");
        assertThat(get(plain, path).statusCode()).isEqualTo(403);
        assertThat(location(get(browser(), path))).contains("/login");
    }

    @Test
    void aPurgedHandlerLeavesTheStatus() throws Exception {
        members(Map.of("rph-leaving", "떠날게시판지기"));
        allow("BOARD", mine.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("rph-leaving"));
        long article = write(member("rph-writer"), mine, "떠난 처리자 글", "본문");
        report("rph-two", mine, article);
        long reportId = reportId("rph-two", article);
        var path = "/boards/" + mine.getCode() + "/reports";
        submitForm(member("rph-leaving"), path, path + "/" + reportId + "/status", Map.of("status", "NO_ACTION"));
        assertThat(row(reportId)).containsEntry("HANDLED_BY", Long.valueOf(userId("rph-leaving")));

        var leaving = userRepository.findByUsername("rph-leaving").orElseThrow();
        leaving.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaving);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaving.getId(), "rph-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(row(reportId)).containsEntry("STATUS", "NO_ACTION").containsEntry("HANDLED_BY", null);
    }
}
