package com.javaboard.controller.board;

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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Administrators' notices (게시판 관리 → 공지): the board's list with a switch on first posts, marking and unmarking a
 * notice (shown above the members' list, audited as BOARD_NOTICE_UPDATE), never a reply, only with the boards menu.
 * Usernames start with "ntc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminNoticeTest extends BoardWebTest {

    private static final String ADMIN = "ntc-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("ntc-writer", "공지쓴이"));
        var hash = passwordEncoder.encode(PASSWORD);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User(ADMIN, hash)), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("ntc-no-menu", hash)), AdminRole.ADMIN));
        board = board(openGroup("ntc_group", "공지 그룹"), "ntc_board", "공지 게시판", true);
    }

    private String path(long article) {
        return "/api/admin/boards/" + board.getId() + "/articles/" + article + "/notice";
    }

    @Test
    void administratorsMarkFirstPostsAsNotices() throws Exception {
        var writer = member("ntc-writer");
        long post = write(writer, board, "알릴 글", "내용");
        long reply = reply(writer, board, post, "답글");

        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, "/admin/boards/" + board.getId() + "/notices")).contains("공지 게시판", "boards-ui/board-notices-", "알릴 글", "공지쓴이",
                "data-id=\"" + post + "\"").containsPattern("data-switch=\"notice\"[^>]*data-id=\"" + post + "\"")
                .as("replies get the secret switch only")
                .doesNotContainPattern("data-switch=\"notice\"[^>]*data-id=\"" + reply + "\"")
                .containsPattern("data-switch=\"secret\"[^>]*data-id=\"" + reply + "\"");
        assertThat(page(admin, "/admin/boards")).contains("href=\"/admin/boards/" + board.getId() + "/notices\"");

        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('HOUR', -1, created_at), "
                + "updated_at = DATEADD('HOUR', -1, created_at) WHERE id = ?", post);
        var marked = sendJson("PUT", path(post), ADMIN, PASSWORD, "{\"notice\":true}");
        assertThat(marked.statusCode()).as(marked.body()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT updated_at = created_at FROM articles WHERE id = ?", Boolean.class, post))
                .as("a notice is not an edit").isTrue();
        assertThat(JsonPath.<Boolean>read(marked.body(), "$.notice")).isTrue();
        assertThat(lastAudit("BOARD_NOTICE_UPDATE").get("detail").toString())
                .isEqualTo("username=" + ADMIN + ", board=ntc_board, notice=true");
        assertThat(page(browser(), "/boards/ntc_board")).containsSubsequence("notice-row", "알릴 글");
        assertThat(page(admin, "/admin/boards/" + board.getId() + "/notices")).contains("공지 해제");

        assertThat(sendJson("PUT", path(post), ADMIN, PASSWORD, "{\"notice\":false}").statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT is_notice FROM articles WHERE id = ?", Boolean.class, post)).isFalse();

        assertThat(sendJson("PUT", path(reply), ADMIN, PASSWORD, "{\"notice\":true}").statusCode()).isEqualTo(409);
        assertThat(sendJson("PUT", path(post), ADMIN, PASSWORD, "{}").statusCode()).isEqualTo(400);
        assertThat(sendJson("PUT", "/api/admin/boards/" + board.getId() + "/articles/999999/notice", ADMIN, PASSWORD,
                "{\"notice\":true}").statusCode()).isEqualTo(404);
        assertThat(sendJson("PUT", path(post), "ntc-no-menu", PASSWORD, "{\"notice\":true}").statusCode()).isEqualTo(403);
        assertThat(jdbcTemplate.queryForObject("SELECT is_notice FROM articles WHERE id = ?", Boolean.class, post)).isFalse();
    }
}
