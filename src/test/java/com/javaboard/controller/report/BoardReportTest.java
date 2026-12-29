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

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reporting posts and comments: once per member and target, with one of the administrators' reasons or "기타" and a
 * text, never one's own, only on boards that use it; the reports kept in {@code board_reports} after the post goes
 * and after a purged member; the admin reasons API and reports list. Usernames start with "rpt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardReportTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board reporting;
    private Board quiet;

    @BeforeAll
    void seed() {
        members(Map.of("rpt-writer", "신고당한이", "rpt-reporter", "신고한이", "rpt-other", "다른신고인", "rpt-leaver", "떠날신고인",
                "rpt-manager", "신고관리인"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("rpt-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("rpt_group", "신고 그룹");
        allow("BOARD_GROUP", group.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("rpt-manager"));
        reporting = boardWithReports(group, "rpt_on");
        quiet = board(group, "rpt_off", "신고 없음", true);
    }

    private Board boardWithReports(BoardGroup group, String code) {
        return boardRepository.save(new Board(group, code,
                new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true)));
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private HttpResponse<String> report(HttpClient client, Board board, long article, String reason, String detail)
            throws Exception {
        return submitForm(client, post(board, article), post(board, article) + "/report", fields(reason, detail));
    }

    private static Map<String, String> fields(String reason, String detail) {
        return detail == null ? Map.of("reason", reason) : Map.of("reason", reason, "detail", detail);
    }

    private long comment(HttpClient client, Board board, long article, String content) throws Exception {
        var response = submitForm(client, post(board, article), post(board, article) + "/comments", Map.of("content", content));
        var matcher = COMMENT_ID.matcher(location(response));
        assertThat(matcher.find()).as(location(response)).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    private Map<String, Object> reportRow(String type, long targetId) {
        return jdbcTemplate.queryForMap("SELECT * FROM board_reports WHERE target_type = ? AND target_id = ?", type, targetId);
    }

    private int reports(String type, long targetId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM board_reports WHERE target_type = ? AND target_id = ?",
                Integer.class, type, targetId);
    }

    @Test
    void aMemberReportsAPostOnceWithAReason() throws Exception {
        long article = write(member("rpt-writer"), reporting, "신고될 글 제목", "본문");
        var reporter = member("rpt-reporter");
        var form = page(reporter, post(reporting, article) + "/report");
        assertThat(form).contains("게시글 신고", "신고될 글 제목", "스팸·광고", "욕설·비방", "value=\"기타\"");
        assertThat(page(reporter, post(reporting, article))).contains("report-link");

        var response = report(reporter, reporting, article, "스팸·광고", "  광고 링크가 있어요  ");
        assertThat(location(response)).endsWith(post(reporting, article));
        assertThat(page(reporter, location(response))).contains("신고했습니다. 관리자가 확인합니다.");
        assertThat(reportRow("ARTICLE", article))
                .containsEntry("REASON", "스팸·광고").containsEntry("DETAIL", "광고 링크가 있어요")
                .containsEntry("TARGET_SUMMARY", "신고될 글 제목").containsEntry("ARTICLE_ID", article)
                .containsEntry("BOARD_ID", reporting.getId())
                .containsEntry("REPORTER_ID", Long.valueOf(userId("rpt-reporter")))
                .containsEntry("TARGET_AUTHOR_ID", Long.valueOf(userId("rpt-writer")));

        // The board's manager (by the group's rule) is told, without the reporter's name.
        var report = reportRow("ARTICLE", article);
        var told = jdbcTemplate.queryForMap("SELECT * FROM notifications WHERE notification_type = 'REPORT' "
                + "AND target_id = ?", report.get("ID"));
        assertThat(((Number) told.get("USER_ID")).longValue()).isEqualTo(Long.parseLong(userId("rpt-manager")));
        assertThat(told.get("ACTOR_ID")).isNull();
        assertThat(told).containsEntry("LINK", "/boards/rpt_on/reports");
        assertThat(page(member("rpt-manager"), "/notifications")).contains("새 신고", "게시글 신고, rpt_on")
                .doesNotContain("신고한이");

        assertThat(page(reporter, post(reporting, article) + "/report")).contains("이미 신고한 게시글입니다.")
                .doesNotContain("신고하기");
        var again = report(reporter, reporting, article, "욕설·비방", null);
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(again.body()).contains("이미 신고한 게시글입니다.");
        assertThat(reports("ARTICLE", article)).isEqualTo(1);
    }

    @Test
    void otherNeedsTextAndUnknownReasonsAreRefused() throws Exception {
        long article = write(member("rpt-writer"), reporting, "기타 신고 글", "본문");
        var reporter = member("rpt-reporter");
        assertThat(report(reporter, reporting, article, "기타", " ").body()).contains("를 고르면 신고 사유를 입력해야 합니다.");
        assertThat(report(reporter, reporting, article, "없는 항목", null).body()).contains("신고 항목을 다시 선택하세요.");
        assertThat(report(reporter, reporting, article, "", null).body()).contains("신고 항목을 선택하세요.");
        assertThat(reports("ARTICLE", article)).isZero();

        report(reporter, reporting, article, "기타", "저작권 침해입니다");
        assertThat(reportRow("ARTICLE", article)).containsEntry("REASON", null).containsEntry("DETAIL", "저작권 침해입니다");
    }

    @Test
    void ownPostsBoardsWithoutReportsAndVisitorsAreRefused() throws Exception {
        var writer = member("rpt-writer");
        long own = write(writer, reporting, "내 글", "본문");
        assertThat(page(writer, post(reporting, own))).doesNotContain("report-link");
        assertThat(get(writer, post(reporting, own) + "/report").statusCode()).isEqualTo(403);

        long plain = write(writer, quiet, "신고 없는 글", "본문");
        var reporter = member("rpt-reporter");
        assertThat(page(reporter, post(quiet, plain))).doesNotContain("report-link");
        assertThat(get(reporter, post(quiet, plain) + "/report").statusCode()).isEqualTo(400);
        assertThat(get(reporter, post(reporting, 999_999) + "/report").statusCode()).isEqualTo(404);

        var guest = browser();
        comment(reporter, reporting, own, "방문자가 볼 댓글");
        assertThat(page(reporter, post(reporting, own))).contains("report-link");
        assertThat(page(guest, post(reporting, own))).as("the post's and the comments'").contains("방문자가 볼 댓글")
                .doesNotContain("report-link");
        assertThat(location(get(guest, post(reporting, own) + "/report"))).contains("/login");
        assertThat(postForm(guest, post(reporting, own) + "/report", Map.of("reason", "스팸·광고")).statusCode()).isIn(302, 403);
        assertThat(reports("ARTICLE", own)).isZero();
    }

    @Test
    void commentsAreReportedLikePosts() throws Exception {
        var writer = member("rpt-writer");
        long article = write(writer, reporting, "댓글 신고 글", "본문");
        var other = member("rpt-other");
        long comment = comment(other, reporting, article, "신고될 댓글 내용");
        assertThat(page(writer, post(reporting, article))).contains("comment-report-link");

        var path = post(reporting, article) + "/comments/" + comment + "/report";
        assertThat(page(writer, path)).contains("댓글 신고", "신고될 댓글 내용");
        var response = submitForm(writer, post(reporting, article), path, fields("욕설·비방", null));
        assertThat(location(response)).endsWith(post(reporting, article) + "?c=" + comment);
        assertThat(page(writer, location(response))).contains("신고했습니다. 관리자가 확인합니다.");
        assertThat(reportRow("COMMENT", comment)).containsEntry("ARTICLE_ID", article)
                .containsEntry("TARGET_SUMMARY", "신고될 댓글 내용").containsEntry("DETAIL", null);
        assertThat(get(other, path).statusCode()).as("own comment").isEqualTo(403);
    }

    @Test
    void reportsStayAfterThePostAndAPurgedReporterGo() throws Exception {
        var writer = member("rpt-writer");
        long article = write(writer, reporting, "지워질 신고 글", "본문");
        report(member("rpt-leaver"), reporting, article, "도배", null);
        report(member("rpt-other"), reporting, article, "불법 정보", null);
        assertThat(location(submitForm(writer, post(reporting, article), post(reporting, article) + "/delete", Map.of())))
                .contains("/boards/" + reporting.getCode());
        assertThat(reports("ARTICLE", article)).isEqualTo(2);

        var leaver = userRepository.findByUsername("rpt-leaver").orElseThrow();
        leaver.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaver);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaver.getId(), "rpt-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(reports("ARTICLE", article)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM board_reports WHERE target_id = ? AND reporter_id IS NULL",
                Integer.class, article)).isEqualTo(1);

        var admin = browser();
        login(admin, "rpt-admin", PASSWORD);
        var list = page(admin, "/admin/reports?board=" + reporting.getId());
        assertThat(list).contains("지워질 신고 글", "(삭제됨)", "신고 2건", "도배", "탈퇴한 회원", "다른신고인", "신고당한이");
    }

    @Test
    void theReportsScreenShowsWhereReportsAreTakenWithTheirSettings() throws Exception {
        var admin = browser();
        login(admin, "rpt-admin", PASSWORD);
        var list = page(admin, "/admin/reports");
        var places = list.substring(list.indexOf("id=\"report-places\""), list.indexOf("aria-labelledby=\"list-title\""));
        assertThat(places).contains("href=\"/admin/boards#board-" + reporting.getId() + ":view\"", ">rpt_on</a>",
                        "href=\"/admin/settings#setting-report.messages\"", ">사용</span>")
                .doesNotContain("#board-" + quiet.getId() + ":", "신고 없음");

        siteSettings().set("report.messages", "false");
        assertThat(page(admin, "/admin/reports")).contains(">안 씀</span>");
        siteSettings().set("report.messages", "true");
    }

    @Test
    void administratorsKeepTheReasons() throws Exception {
        var saved = sendJson("PUT", "/api/admin/reports/reasons", "rpt-admin", PASSWORD,
                "{\"reasons\":\" 광고 \\n\\n광고\\n기타\\n허위 사실\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.reasons", java.util.List.class)).containsExactly("광고", "허위 사실");
        assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("target_id", "report.reasons");

        long article = write(member("rpt-writer"), reporting, "새 항목 글", "본문");
        var reporter = member("rpt-reporter");
        assertThat(page(reporter, post(reporting, article) + "/report")).contains("허위 사실").doesNotContain("스팸·광고");
        assertThat(sendJson("PUT", "/api/admin/reports/reasons", "rpt-admin", PASSWORD,
                "{\"reasons\":\"" + "가".repeat(51) + "\"}").statusCode()).isEqualTo(400);

        sendJson("PUT", "/api/admin/reports/reasons", "rpt-admin", PASSWORD,
                "{\"reasons\":\"스팸·광고\\n욕설·비방\\n음란·선정적인 내용\\n개인정보 노출\\n불법 정보\\n도배\"}");
    }
}
