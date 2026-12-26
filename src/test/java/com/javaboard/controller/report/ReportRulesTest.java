package com.javaboard.controller.report;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.report.ReportRules;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The report rules (신고 남용 방지, site settings report.*, off by default in tests): false reports marked by an
 * administrator, days since joining, a daily limit, the same member once a while, no reporting for a while after being
 * reported; refused members are not told until when. Received messages are reported like posts. The report policy page
 * shows the settings. Usernames start with "rr-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReportRulesTest extends BoardWebTest {

    private static final String ADMIN = "rr-admin";
    private static final String REFUSED = "지금은 신고할 수 없습니다.";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("rr-writer", "규칙작가", "rr-writer2", "규칙작가둘", "rr-reporter", "규칙신고인",
                "rr-other", "규칙다른이", "rr-new", "규칙새회원"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("rr_group", "신고 규칙 그룹");
        board = boardRepository.save(new Board(group, "rr_board",
                new BoardSettings("rr_board", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true)));
    }

    @AfterEach
    void rulesOff() {
        for (var key : List.of(ReportRules.FALSE_LIMIT_KEY, ReportRules.MEMBER_DAYS_KEY, ReportRules.DAILY_LIMIT_KEY,
                ReportRules.SAME_MEMBER_DAYS_KEY, ReportRules.REPORTED_DAYS_KEY, ReportRules.MIN_POINTS_KEY)) {
            rule(key, 0);
        }
        jdbcTemplate.update("DELETE FROM board_reports WHERE reporter_id IN (SELECT id FROM users WHERE username LIKE 'rr-%')");
    }

    private void rule(String key, int value) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                String.valueOf(value), key)).isEqualTo(1);
    }

    private static String post(long id) {
        return "/boards/rr_board/" + id;
    }

    private HttpResponse<String> report(HttpClient client, long article) throws Exception {
        return submitForm(client, post(article), post(article) + "/report", Map.of("reason", "스팸·광고"));
    }

    private boolean reported(HttpResponse<String> response) {
        return response.statusCode() == 302;
    }

    @Test
    void falseReportsMarkedByAnAdministratorStopReportingAndTheFormDoesNotSayUntilWhen() throws Exception {
        rule(ReportRules.FALSE_LIMIT_KEY, 1);
        var writer = member("rr-writer");
        long first = write(writer, board, "첫 글", "본문");
        long second = write(writer, board, "둘째 글", "본문");
        var reporter = member("rr-reporter");
        assertThat(reported(report(reporter, first))).isTrue();
        long reportId = jdbcTemplate.queryForObject("SELECT id FROM board_reports WHERE target_id = ? AND target_type = 'ARTICLE'",
                Long.class, first);

        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, "/admin/reports")).contains("report-false-toggle", "data-false=\"true\"");
        assertThat(sendJson("PUT", "/api/admin/reports/" + reportId + "/false", ADMIN, PASSWORD, "{\"falseReport\":true}").statusCode())
                .isEqualTo(200);
        assertThat(page(admin, "/admin/reports")).contains("class=\"report-false", "허위신고 취소");
        assertThat(lastAudit("REPORT_FALSE_MARK").get("detail").toString()).contains("false=true");

        var form = page(reporter, post(second) + "/report");
        assertThat(form).contains(REFUSED, "href=\"/report-policy\"").doesNotContain("name=\"reason\"");
        var refused = report(reporter, second);
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains(REFUSED).doesNotContain("일 뒤", "까지 신고");

        // Taking the mark away lets them report again.
        sendJson("PUT", "/api/admin/reports/" + reportId + "/false", ADMIN, PASSWORD, "{\"falseReport\":false}");
        assertThat(reported(report(reporter, second))).isTrue();
    }

    @Test
    void newMembersTheDailyLimitTheSameMemberAndReportedMembersAreRefused() throws Exception {
        var writer = member("rr-writer");
        var writer2 = member("rr-writer2");
        long a = write(writer, board, "가 글", "본문");
        long b = write(writer, board, "나 글", "본문");
        long c = write(writer2, board, "다 글", "본문");
        long d = write(writer2, board, "라 글", "본문");
        var reporter = member("rr-reporter");

        rule(ReportRules.MEMBER_DAYS_KEY, 3);
        assertThat(page(member("rr-new"), post(a) + "/report")).as("joined just now").contains(REFUSED);
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE username = 'rr-reporter'",
                Timestamp.from(Instant.now().minusSeconds(4 * 24 * 3600)));
        rule(ReportRules.SAME_MEMBER_DAYS_KEY, 90);
        assertThat(reported(report(reporter, a))).isTrue();
        assertThat(page(reporter, post(b) + "/report")).as("the same writer again").contains(REFUSED);

        rule(ReportRules.SAME_MEMBER_DAYS_KEY, 0);
        rule(ReportRules.DAILY_LIMIT_KEY, 2);
        assertThat(reported(report(reporter, b))).isTrue();
        assertThat(report(reporter, c).body()).as("a third report today").contains(REFUSED);

        rule(ReportRules.DAILY_LIMIT_KEY, 0);
        rule(ReportRules.REPORTED_DAYS_KEY, 7);
        assertThat(page(writer, post(c) + "/report")).as("rr-writer was reported").contains(REFUSED);
        assertThat(reported(report(reporter, d))).as("the reporter was not").isTrue();
    }

    @Test
    void receivedMessagesAreReportedAndListedForAdministratorsAndTheReporter() throws Exception {
        var sender = member("rr-other");
        var receiver = member("rr-reporter");
        submitForm(sender, "/messages/write", "/messages/write",
                Map.of("recipients", "규칙신고인", "title", "광고 쪽지", "content", "사세요"));
        long message = jdbcTemplate.queryForObject("SELECT m.id FROM messages m JOIN users u ON u.id = m.sender_id "
                + "WHERE u.username = 'rr-other' AND m.title = '광고 쪽지'", Long.class);

        assertThat(page(receiver, "/messages/" + message)).contains("message-report", "/messages/" + message + "/report");
        assertThat(page(sender, "/messages/" + message)).as("the sender's own").doesNotContain("message-report");
        assertThat(page(receiver, "/messages/" + message + "/report")).contains("쪽지 신고", "광고 쪽지");
        var response = submitForm(receiver, "/messages/" + message + "/report", "/messages/" + message + "/report",
                Map.of("reason", "스팸·광고"));
        assertThat(location(response)).isEqualTo("/messages/" + message + "?reported");
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM board_reports WHERE target_type = 'MESSAGE' AND target_id = ?", message))
                .containsEntry("BOARD_ID", null).containsEntry("TARGET_AUTHOR_ID", Long.valueOf(userId("rr-other")));
        assertThat(page(receiver, "/messages/" + message + "/report")).contains("이미 신고한 쪽지입니다.");
        assertThat(get(sender, "/messages/" + message + "/report").statusCode()).as("not received").isEqualTo(404);

        assertThat(page(receiver, "/my/reports")).contains("[쪽지]", "href=\"/messages/" + message + "\"", "광고 쪽지");
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, "/admin/reports")).satisfies(inOrder(">쪽지<", "광고 쪽지 - 사세요"))
                .doesNotContain("(삭제된 게시판)");

        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = ?", ReportRules.MESSAGES_KEY);
        try {
            assertThat(page(receiver, "/messages/" + message)).doesNotContain("message-report");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", ReportRules.MESSAGES_KEY);
        }
    }

    @Test
    void thePolicyPageShowsTheRulesAsSet() throws Exception {
        rule(ReportRules.DAILY_LIMIT_KEY, 3);
        rule(ReportRules.REPORTED_DAYS_KEY, 7);
        assertThat(page(browser(), "/report-policy")).contains("신고 정책", "신고는 하루 3회까지",
                "다른 회원에게 신고를 받으면 7일 동안", "언제 다시 신고할 수 있는지 따로 알려 드리지 않습니다")
                .doesNotContain("가입하고");
    }
}
