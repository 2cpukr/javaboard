package com.javaboard.controller.admin.dashboard;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.report.BoardReportQueryService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The dashboard's 할 일 line: open reports for administrators with the reports menu, and the questions waiting on the
 * inquiry boards the administrator looks after; nothing waiting (or nothing they may open), no line. Usernames start
 * with "todo-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminTodosTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private BoardReportQueryService reports;

    private Board questions;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("todo-writer", "할일글쓴이", "todo-reader", "할일신고자"));
        admin("todo-super", AdminRole.SUPER_ADMIN);
        admin("todo-keeper", AdminRole.ADMIN);
        admin("todo-nobody", AdminRole.ADMIN);
        grantAllAdminMenus(admin("todo-reports", AdminRole.ADMIN));
        var group = openGroup("todo_group", "할 일 그룹");
        questions = board(group, "todo_questions", "할일 문의", true);
        grantDefaults("BOARD", questions.getId());
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                questions.getId());
        allow("BOARD", questions.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("todo-keeper"));
        plain = boardWithReports(group);
        grantDefaults("BOARD", plain.getId());
    }

    private AdminUser admin(String username, AdminRole role) {
        return adminUserRepository.save(new AdminUser(
                userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))), role));
    }

    private Board boardWithReports(BoardGroup group) {
        return boardRepository.save(new Board(group, "todo_plain", new BoardSettings("할일 자유", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true)));
    }

    private String dashboard(String username) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        return page(client, "/admin/dashboard");
    }

    private static String line(String href, String name, long count) {
        return "href=\"" + href + "\" class=\"todo TODO <span>" + name + "</span> COUNT" + count + "</span>";
    }

    /** The page with the parts of the line that only style it shortened, to compare a whole entry. */
    private static String entries(String page) {
        return page.replaceAll("\\s+", " ").replaceAll("class=\"todo [^\"]*\">", "class=\"todo TODO")
                .replaceAll("<span class=\"todo-count[^\"]*\">", "COUNT");
    }

    @Test
    void theDashboardShowsWhatWaitsForEachAdministrator() throws Exception {
        var writer = member("todo-writer");
        long question = write(writer, questions, "할일 질문", "답 주세요");
        write(writer, questions, "할일 질문 둘", "답 주세요");
        long post = write(writer, plain, "할일 신고 글", "본문");
        var url = "/boards/todo_plain/" + post;
        submitForm(member("todo-reader"), url, url + "/report", Map.of("reason", "도배"));
        long open = reports.statusCounts(null).get(ReportStatus.OPEN); // other tests' reports count too

        var waiting = line("/boards/todo_questions/waiting", "할일 문의", 2);
        var reported = line("/admin/reports", "신고", open);
        assertThat(entries(dashboard("todo-super"))).contains("id=\"todos\"", waiting, reported)
                .doesNotContain("<span>할일 자유</span>");
        assertThat(entries(dashboard("todo-keeper"))).as("manages the board, no reports menu").contains(waiting)
                .doesNotContain("<span>신고</span>");
        assertThat(entries(dashboard("todo-reports"))).as("the reports menu, no board").contains(reported)
                .doesNotContain("할일 문의");
        assertThat(dashboard("todo-nobody")).doesNotContain("id=\"todos\"");

        var asked = "/boards/todo_questions/" + question;
        var keeper = browser();
        login(keeper, "todo-keeper", PASSWORD);
        submitForm(keeper, asked, asked + "/comments", Map.of("content", "답변입니다"));
        assertThat(entries(dashboard("todo-keeper"))).as("one answered")
                .contains(line("/boards/todo_questions/waiting", "할일 문의", 1));
    }

    @Test
    void anInquiryBoardVisitorsWriteOnOpensItsList() throws Exception {
        var consult = board(openGroup("todo_consult_group", "할일 상담 그룹"), "todo_consult", "할일 상담", true);
        grantDefaults("BOARD", consult.getId());
        write(member("todo-writer"), consult, "상담 질문", "연락 주세요");
        jdbcTemplate.update("UPDATE boards SET skin = 'guest_inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                consult.getId());
        assertThat(entries(dashboard("todo-super"))).contains(line("/boards/todo_consult", "할일 상담", 1));

        jdbcTemplate.update("UPDATE boards SET is_active = FALSE WHERE id = ?", consult.getId());
        assertThat(dashboard("todo-super")).as("a closed board").doesNotContain("<span>할일 상담</span>");
    }
}
