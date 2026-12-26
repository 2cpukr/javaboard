package com.javaboard.controller.report;

import com.javaboard.controller.board.BoardWebTest;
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

import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Handling reports (신고 처리): each reported post or comment once with everyone who reported it; the status (미처리,
 * 처리 완료, 조치 불필요, 보류) with who set it and when, for every report of it at once; administrators on the admin
 * screen (filtered by status, 미처리 first), a board's managers on their own board only, who may delete it from the list.
 * A manager's deletion finishes the reports, the author's own does not. Usernames start with "rph-".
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

    private static String reports(Board board) {
        return "/boards/" + board.getCode() + "/reports";
    }

    private void report(String username, Board board, long article) throws Exception {
        report(username, board, article, "도배");
    }

    private void report(String username, Board board, long article, String reason) throws Exception {
        submitForm(member(username), post(board, article), post(board, article) + "/report", Map.of("reason", reason));
    }

    /** Writes a comment, has another member report it, and returns the report's id. */
    private long reportedComment(Board board, long article, String content) throws Exception {
        var path = post(board, article);
        submitForm(member("rph-writer"), path, path + "/comments", Map.of("content", content));
        long comment = jdbcTemplate.queryForObject("SELECT MAX(id) FROM article_comments WHERE article_id = ?", Long.class, article);
        submitForm(member("rph-one"), path, path + "/comments/" + comment + "/report", Map.of("reason", "욕설·비방"));
        return jdbcTemplate.queryForObject("SELECT id FROM board_reports WHERE target_type = 'COMMENT' AND target_id = ?",
                Long.class, comment);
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
        assertThat(page(manager, location(done))).contains("보류로 바꿨습니다.").doesNotContain("게시판지기 처리 글");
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
    void whatWasReportedIsListedOnceWithEveryoneWhoReportedIt() throws Exception {
        long article = write(member("rph-writer"), mine, "여럿이 신고한 글", "본문");
        report("rph-one", mine, article, "도배");
        report("rph-two", mine, article, "스팸·광고");

        var list = page(member("rph-manager"), reports(mine));
        assertThat(list).containsOnlyOnce(">여럿이 신고한 글</a>").contains("신고 2건", "신고자 ")
                .satisfies(inOrder(">여럿이 신고한 글</a>", "처리신고2, 처리신고1", "스팸·광고", "도배", "삭제", "보류", "조치 불필요", "처리 완료"));

        var admin = browser();
        login(admin, "rph-admin", PASSWORD);
        var table = page(admin, "/admin/reports?board=" + mine.getId());
        assertThat(table).containsOnlyOnce(">여럿이 신고한 글</a>").contains("신고 2건",
                "data-id=\"" + reportId("rph-one", article) + "\"", "data-id=\"" + reportId("rph-two", article) + "\"");
        assertThat(table.substring(table.indexOf("id=\"report-status-tabs\""))).as("the tab counts posts, not reports")
                .containsPattern("미처리</span>\\s*<span class=\"tabular-nums\">" + openTargets(mine) + "</span>");
    }

    private long openTargets(Board board) {
        return jdbcTemplate.queryForObject("SELECT COUNT(DISTINCT target_type || target_id) FROM board_reports "
                + "WHERE board_id = ? AND status = 'OPEN'", Long.class, board.getId());
    }

    @Test
    void deletingFromTheListFinishesEveryReportOfThePost() throws Exception {
        long article = write(member("rph-writer"), mine, "목록에서 지울 글", "본문");
        report("rph-one", mine, article);
        report("rph-two", mine, article);
        long commentReport = reportedComment(mine, article, "함께 신고된 댓글");
        long first = reportId("rph-one", article);
        long second = reportId("rph-two", article);

        var manager = member("rph-manager");
        var deleted = submitForm(manager, reports(mine), reports(mine) + "/" + second + "/delete",
                Map.of("list", "open", "page", "1"));
        assertThat(location(deleted)).endsWith(reports(mine) + "?status=open");
        assertThat(page(manager, location(deleted))).contains("게시글을 삭제하고 처리 완료로 바꿨습니다.")
                .doesNotContain("목록에서 지울 글", "함께 신고된 댓글");
        assertThat(get(manager, post(mine, article)).statusCode()).isEqualTo(404);
        var managerId = Long.valueOf(userId("rph-manager"));
        for (long report : new long[] {first, second, commentReport}) {
            assertThat(row(report)).containsEntry("STATUS", "DONE").containsEntry("HANDLED_BY", managerId);
        }
        assertThat(lastAudit("REPORT_HANDLE")).containsEntry("target_id", String.valueOf(first))
                .containsEntry("board_id", mine.getId());
        assertThat(lastAudit("REPORT_HANDLE").get("detail").toString()).contains("reports=3", "deleted=true");
        assertThat(lastAudit("ARTICLE_DELETE")).containsEntry("target_id", String.valueOf(article));
        assertThat(page(manager, reports(mine) + "?status=done")).contains("목록에서 지울 글", "(삭제됨)", "함께 신고된 댓글");
    }

    @Test
    void aReportedCommentIsDeletedInPlaceAndThePostStays() throws Exception {
        long article = write(member("rph-writer"), mine, "댓글만 지울 글", "본문");
        report("rph-two", mine, article);
        long report = reportedComment(mine, article, "목록에서 지울 댓글");

        var manager = member("rph-manager");
        var answer = submitInPlace(manager, reports(mine), reports(mine) + "/" + report + "/delete", Map.of());
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        assertThat(JsonPath.parse(answer.body()).read("$.message", String.class)).isEqualTo("댓글을 삭제하고 처리 완료로 바꿨습니다.");
        assertThat(row(report)).containsEntry("STATUS", "DONE");
        assertThat(row(reportId("rph-two", article))).as("the post's own report waits").containsEntry("STATUS", "OPEN");
        assertThat(page(manager, post(mine, article))).contains("댓글만 지울 글").doesNotContain("목록에서 지울 댓글");

        var set = submitInPlace(manager, reports(mine), reports(mine) + "/" + reportId("rph-two", article) + "/status",
                Map.of("status", "NO_ACTION"));
        assertThat(JsonPath.parse(set.body()).read("$.message", String.class)).isEqualTo("조치 불필요로 바꿨습니다.");
    }

    @Test
    void aPostThatCannotBeDeletedKeepsItsReport() throws Exception {
        long article = write(member("rph-writer"), mine, "답글이 달린 신고 글", "본문");
        reply(member("rph-plain"), mine, article, "답글");
        report("rph-one", mine, article);
        long report = reportId("rph-one", article);

        var manager = member("rph-manager");
        var refused = submitInPlace(manager, reports(mine), reports(mine) + "/" + report + "/delete", Map.of());
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(JsonPath.parse(refused.body()).read("$.error", String.class)).isEqualTo("답글이 달린 글은 삭제할 수 없습니다.");
        assertThat(row(report)).containsEntry("STATUS", "OPEN");
        assertThat(page(manager, reports(mine))).contains("답글이 달린 신고 글");
    }

    @Test
    void deletingOnThePostOrMovingItFinishesItsReportsTooButTheAuthorsOwnDeletionDoesNot() throws Exception {
        var manager = member("rph-manager");
        long onPage = write(member("rph-writer"), mine, "글에서 지울 글", "본문");
        report("rph-one", mine, onPage);
        long onPageReport = reportId("rph-one", onPage);
        submitForm(manager, post(mine, onPage), post(mine, onPage) + "/delete", Map.of());
        assertThat(row(onPageReport)).containsEntry("STATUS", "DONE").containsEntry("HANDLED_BY", Long.valueOf(userId("rph-manager")));

        var next = board(groupRepository.findById(mine.getGroup().getId()).orElseThrow(), "rph_next", "처리 옮길 곳", true);
        grantDefaults("BOARD", next.getId());
        allow("BOARD", next.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("rph-manager"));
        long moved = write(member("rph-writer"), mine, "옮겨서 끝낼 글", "본문");
        report("rph-one", mine, moved);
        long movedReport = reportId("rph-one", moved);
        var copy = post(mine, moved) + "/copy";
        postId(submitForm(manager, copy, copy, Map.of("target", "rph_next", "move", "true")));
        assertThat(row(movedReport)).containsEntry("STATUS", "DONE");

        long own = write(member("rph-writer"), mine, "글쓴이가 지운 글", "본문");
        report("rph-one", mine, own);
        long ownReport = reportId("rph-one", own);
        submitForm(member("rph-writer"), post(mine, own), post(mine, own) + "/delete", Map.of());
        assertThat(row(ownReport)).as("a manager still sees what was reported").containsEntry("STATUS", "OPEN");
        assertThat(page(manager, reports(mine))).satisfies(inOrder("(삭제됨)", "글쓴이가 지운 글"));
        var gone = submitInPlace(manager, reports(mine), reports(mine) + "/" + ownReport + "/delete", Map.of());
        assertThat(gone.statusCode()).as("nothing left to delete").isEqualTo(404);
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
