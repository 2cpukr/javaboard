package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: on the boards an administrator who is not a top administrator may do what their member account may (secret
 * posts, 1:1 inquiries and others' posts only where they manage the board). Who handles reports reads a reported post
 * and makes it secret, nothing else.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminBoardRightsSecurityTest extends BoardWebTest {

    /** No menu at all. */
    private static final String PLAIN = "admrights-plain";
    /** Manages the free board with their member account. */
    private static final String KEEPER = "admrights-keeper";
    /** Handles reports. */
    private static final String REPORTS = "admrights-reports";
    /** May only look at reports. */
    private static final String LOOKER = "admrights-looker";
    private static final String TOP = "admrights-top";

    @Autowired private AdminUserRepository admins;

    private Board free;
    private Board inquiry;
    private Board closed;
    private long secret;
    private long question;
    private Long writerId;

    @BeforeAll
    void seed() throws Exception {
        admin(PLAIN, AdminRole.ADMIN);
        admin(KEEPER, AdminRole.ADMIN);
        admin(TOP, AdminRole.SUPER_ADMIN);
        var reports = admin(REPORTS, AdminRole.ADMIN);
        allowReports(reports, AclPermission.READ);
        allowReports(reports, AclPermission.MANAGE);
        allowReports(admin(LOOKER, AdminRole.ADMIN), AclPermission.READ);
        members(Map.of("admrights-writer", "권한글쓴이"));
        writerId = Long.valueOf(userId("admrights-writer"));

        var group = openGroup("admrights_group", "관리자 권한 그룹");
        free = board(group, "admrights_free", "자유", true);
        inquiry = board(group, "admrights_inquiry", "1:1 문의", true);
        closed = board(group, "admrights_closed", "닫힌 곳", true);
        grantDefaults("BOARD", free.getId());
        grantDefaults("BOARD", inquiry.getId());
        allow("BOARD", free.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId(KEEPER));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE}) {
            allow("BOARD", closed.getId(), permission, AclSubjectType.USER, String.valueOf(writerId));
        }
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                inquiry.getId());
        var writer = member("admrights-writer");
        secret = write(writer, free, "admrightssecret 제목", "admrightstext 비밀 본문");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        question = write(writer, inquiry, "admrightsquestion 문의", "admrightstext 문의 본문");
    }

    @Test
    void anAdministratorReadsClosedPostsOnlyOnTheBoardsTheyManage() throws Exception {
        for (var name : new String[]{PLAIN, REPORTS, LOOKER}) {
            var admin = admin(name);
            assertThat(status(admin, post(free, secret))).as(name).isEqualTo(403);
            assertThat(status(admin, post(inquiry, question))).as(name).isEqualTo(403);
            assertThat(status(admin, "/boards/" + closed.getCode())).as(name).isEqualTo(403);
            assertThat(page(admin, "/boards/" + inquiry.getCode())).as(name).doesNotContain("admrightsquestion");
            assertThat(page(admin, "/search?q=admrightstext")).as(name).doesNotContain("비밀 본문", "문의 본문");
        }
        var keeper = admin(KEEPER);
        assertThat(page(keeper, post(free, secret))).contains("비밀 본문");
        assertThat(status(keeper, post(inquiry, question))).isEqualTo(403);
        var top = admin(TOP);
        assertThat(page(top, post(inquiry, question))).contains("문의 본문");
        assertThat(page(top, "/search?q=admrightstext")).contains("admrightssecret", "admrightsquestion");
    }

    @Test
    void anAdministratorDeletesOthersPostsOnlyOnTheBoardsTheyManage() throws Exception {
        long article = write(member("admrights-writer"), free, "지우기 시험", "본문");
        var plain = admin(PLAIN);
        assertThat(page(plain, post(free, article))).doesNotContain(post(free, article) + "/delete");
        submitForm(plain, post(free, article), post(free, article) + "/delete", Map.of());
        assertThat(exists(article)).isTrue();

        var keeper = admin(KEEPER);
        submitForm(keeper, post(free, article), post(free, article) + "/delete", Map.of());
        assertThat(exists(article)).isFalse();
    }

    @Test
    void whoHandlesReportsReadsAReportedPostAndHidesItButDoesNotDeleteIt() throws Exception {
        var writer = member("admrights-writer");
        long reported = write(writer, closed, "신고된 글", "admrightsreported 본문");
        long other = write(writer, closed, "신고 안 된 글", "admrightsother 본문");
        var handler = admin(REPORTS);
        assertThat(status(handler, post(closed, reported))).as("not reported yet").isEqualTo(403);

        report(closed, reported, null);
        var shown = page(handler, post(closed, reported));
        assertThat(shown).contains("admrightsreported 본문", "secret-button")
                .doesNotContain(post(closed, reported) + "/delete", post(closed, reported) + "/copy",
                        "class=\"notice-button", "신고 안 된 글");
        assertThat(status(handler, post(closed, other))).isEqualTo(403);
        assertThat(status(admin(LOOKER), post(closed, reported))).as("may only look at the report list").isEqualTo(403);
        assertThat(status(admin(PLAIN), post(closed, reported))).isEqualTo(403);

        submitForm(handler, post(closed, reported), post(closed, reported) + "/secret", Map.of("secret", "true"));
        assertThat(jdbcTemplate.queryForObject("SELECT is_secret FROM articles WHERE id = ?", Boolean.class, reported)).isTrue();
        assertThat(page(handler, post(closed, reported))).as("still open to undo it").contains("admrightsreported 본문");
        submitForm(handler, post(closed, reported), post(closed, reported) + "/delete", Map.of());
        assertThat(exists(reported)).isTrue();
        submitForm(handler, post(closed, reported), post(closed, other) + "/secret", Map.of("secret", "true"));
        assertThat(jdbcTemplate.queryForObject("SELECT is_secret FROM articles WHERE id = ?", Boolean.class, other)).isFalse();
    }

    @Test
    void whoHandlesReportsHidesAReportedCommentButDoesNotDeleteIt() throws Exception {
        var writer = member("admrights-writer");
        long article = write(writer, free, "댓글 신고", "본문");
        submitForm(writer, post(free, article), post(free, article) + "/comments", Map.of("content", "신고된 댓글"));
        long comment = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, article);
        var path = post(free, article) + "/comments/" + comment;
        report(free, article, comment);

        var handler = admin(REPORTS);
        assertThat(page(handler, post(free, article))).contains(path + "/secret").doesNotContain(path + "/delete");
        submitForm(handler, post(free, article), path + "/delete", Map.of());
        submitForm(handler, post(free, article), path + "/secret", Map.of("secret", "true"));
        assertThat(jdbcTemplate.queryForObject("SELECT is_secret FROM article_comments WHERE id = ? AND is_deleted = FALSE",
                Boolean.class, comment)).isTrue();
    }

    @Test
    void onesOwnReportOpensNothing() throws Exception {
        long article = write(member("admrights-writer"), closed, "스스로 신고", "본문");
        report(closed, article, null, Long.valueOf(userId(REPORTS)));
        assertThat(status(admin(REPORTS), post(closed, article))).isEqualTo(403);
    }

    @Test
    void theAuthorsPostsFromTheReportListLeaveOutWhatTheBoardsHide() throws Exception {
        var writer = member("admrights-writer");
        submitForm(writer, post(free, secret), post(free, secret) + "/comments", Map.of("content", "admrightscomment 비밀 댓글"));
        jdbcTemplate.update("UPDATE article_comments SET is_secret = TRUE WHERE article_id = ?", secret);
        var path = "/admin/reports/authors/" + writerId;
        var handler = admin(REPORTS);
        assertThat(page(handler, path)).contains("admrightssecret").doesNotContain("admrightsquestion");
        assertThat(page(handler, path + "?type=comments")).contains("비밀 댓글입니다.").doesNotContain("admrightscomment");
        var top = admin(TOP);
        assertThat(page(top, path)).contains("admrightsquestion");
        assertThat(page(top, path + "?type=comments")).contains("admrightscomment");
    }

    private void report(Board board, long article, Long comment) {
        report(board, article, comment, null);
    }

    private void report(Board board, long article, Long comment, Long reporter) {
        jdbcTemplate.update("INSERT INTO board_reports (board_id, article_id, target_type, target_id, target_author_id, "
                        + "target_summary, reporter_id, status, created_at) VALUES (?, ?, ?, ?, ?, '요약', ?, 'OPEN', NOW())",
                board.getId(), article, comment == null ? "ARTICLE" : "COMMENT", comment == null ? article : comment, writerId,
                reporter);
    }

    private boolean exists(long article) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Integer.class, article) == 1;
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private int status(HttpClient client, String path) throws Exception {
        return get(client, path).statusCode();
    }

    private HttpClient admin(String username) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        return client;
    }

    private AdminUser admin(String username, AdminRole role) {
        return admins.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))), role));
    }

    private void allowReports(AdminUser admin, AclPermission permission) {
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "reports", permission, AclSubjectType.ADMIN,
                String.valueOf(admin.getId())));
    }
}
