package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Site-wide notices (전체 공지): administrators mark a first post on its page, and it is listed above the own notices
 * of every board that shows them (each board's choice, shown by default), linked to its own board; never on a board
 * that hides them, while searching, or from a board the viewer may not list. Usernames start with "gnt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GlobalNoticeTest extends BoardWebTest {

    private static final String ADMIN = "gnt-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board source;
    private Board showing;
    private Board hiding;
    private Board staff;

    @BeforeAll
    void seed() {
        members(Map.of("gnt-writer", "전체공지작가"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("gnt_group", "전체 공지 그룹");
        source = board(group, "gnt_source", "알림 게시판", true);
        showing = board(group, "gnt_show", "보이는 게시판", true);
        hiding = board(group, "gnt_hide", "숨기는 게시판", true);
        jdbcTemplate.update("UPDATE boards SET show_global_notices = FALSE WHERE id = ?", hiding.getId());
        var closed = groupRepository.save(new BoardGroup("gnt_staff", "운영 그룹", 0, true));
        allow("BOARD_GROUP", closed.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "9");
        staff = board(closed, "gnt_staff", "운영 게시판", true);
    }

    private String view(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    @Test
    void administratorsShowAPostOnEveryBoardThatAllowsIt() throws Exception {
        var writer = member("gnt-writer");
        long post = write(writer, source, "모두 보세요", "내용");
        long reply = reply(writer, source, post, "답글");
        var admin = browser();
        login(admin, ADMIN, PASSWORD);

        assertThat(page(writer, view(source, post))).doesNotContain("전체 공지로");
        var refused = submitForm(writer, view(source, post), view(source, post) + "/global-notice", Map.of("notice", "true"));
        assertThat(refused.statusCode()).isEqualTo(403);

        assertThat(page(admin, view(source, post))).contains("global-notice-button", "전체 공지로");
        assertThat(page(admin, view(source, reply))).doesNotContain("global-notice-button");
        assertThat(location(submitForm(admin, view(source, post), view(source, post) + "/global-notice",
                Map.of("notice", "true")))).isEqualTo(view(source, post));
        assertThat(lastAudit("ARTICLE_GLOBAL_NOTICE").get("detail").toString())
                .contains("board=gnt_source", "global_notice=true");
        assertThat(page(admin, view(source, post))).contains("전체 공지 해제");

        var visitor = browser();
        assertThat(page(visitor, "/boards/gnt_show")).containsSubsequence("notice-row", "href=\"" + view(source, post) + "\"",
                "모두 보세요");
        assertThat(page(visitor, "/boards/gnt_hide")).as("the board hides them").doesNotContain("모두 보세요");
        assertThat(page(visitor, "/boards/gnt_show?field=TITLE&q=아무거나")).as("not while searching")
                .doesNotContain("모두 보세요");

        long secret = write(admin, staff, "운영진 전체 공지", "내용");
        submitForm(admin, view(staff, secret), view(staff, secret) + "/global-notice", Map.of("notice", "true"));
        assertThat(page(visitor, "/boards/gnt_show")).as("a board the visitor may not list")
                .contains("모두 보세요").doesNotContain("운영진 전체 공지");
        assertThat(page(admin, "/boards/gnt_show")).contains("운영진 전체 공지");

        submitForm(admin, view(source, post), view(source, post) + "/global-notice", Map.of("notice", "false"));
        assertThat(page(visitor, "/boards/gnt_show")).doesNotContain("모두 보세요");
        assertThat(jdbcTemplate.queryForObject("SELECT is_global_notice FROM articles WHERE id = ?", Boolean.class, post))
                .isFalse();
        submitForm(admin, view(staff, secret), view(staff, secret) + "/global-notice", Map.of("notice", "false"));
    }

    @Test
    void eachBoardChoosesWithARadioButtonShownByDefault() throws Exception {
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        var html = page(admin, "/admin/boards");
        assertThat(html).contains("name=\"showGlobalNotices\" value=\"true\" checked", "name=\"showGlobalNotices\" value=\"false\"")
                .contains("data-show-global-notices=\"true\"", "data-show-global-notices=\"false\"");
    }
}
