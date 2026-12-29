package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.settings.DisplayTime;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Group and site-wide notices (그룹·전체 공지): the managers of a board group put a first post on the other boards of
 * their group, a top administrator on every board, another administrator on the boards they manage, from a start
 * until an end, with the form on the post; listed above the
 * boards' own notices, linked to the post's own board; never on a board that hides them, while searching, outside
 * their period, or from a board the viewer may not list. Usernames start with "gnt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GlobalNoticeTest extends BoardWebTest {

    private static final String ADMIN = "gnt-admin";
    private static final String TOP = "gnt-top";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private DisplayTime displayTime;

    private Board source;
    private Board sibling;
    private Board hiding;
    private Board elsewhere;
    private Board staff;

    @BeforeAll
    void seed() {
        members(Map.of("gnt-writer", "전체공지작가", "gnt-manager", "그룹지기"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User(TOP, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        var group = openGroup("gnt_group", "전체 공지 그룹");
        allow("BOARD_GROUP", group.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("gnt-manager"));
        source = board(group, "gnt_source", "알림 게시판", true);
        sibling = board(group, "gnt_sibling", "같은 그룹 게시판", true);
        hiding = board(group, "gnt_hide", "숨기는 게시판", true);
        jdbcTemplate.update("UPDATE boards SET show_global_notices = FALSE WHERE id = ?", hiding.getId());
        elsewhere = board(openGroup("gnt_other", "다른 그룹"), "gnt_other", "다른 그룹 게시판", true);
        var closed = groupRepository.save(new BoardGroup("gnt_staff", "운영 그룹", 0, true));
        allow("BOARD_GROUP", closed.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "9");
        staff = board(closed, "gnt_staff", "운영 게시판", true);
        // The (not top) administrator looks after the other group's board only.
        grantDefaults("BOARD", elsewhere.getId());
        allow("BOARD", elsewhere.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId(ADMIN));
    }

    private String view(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private String list(Board board) throws Exception {
        return page(browser(), "/boards/" + board.getCode());
    }

    private String in(Duration from) {
        return displayTime.toInput(Instant.now().plus(from));
    }

    private HttpResponse<String> mark(HttpClient client, Board board, long id, String scope, String startsAt,
                                      String endsAt) throws Exception {
        return submitForm(client, view(board, id), view(board, id) + "/global-notice",
                Map.of("scope", scope, "startsAt", startsAt, "endsAt", endsAt));
    }

    @Test
    void groupManagersReachTheirGroupAndAdministratorsEveryBoardForAPeriod() throws Exception {
        var writer = member("gnt-writer");
        long post = write(writer, source, "모두 보세요", "내용");
        long reply = reply(writer, source, post, "답글");
        var manager = member("gnt-manager");
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        var top = browser();
        login(top, TOP, PASSWORD);

        assertThat(page(writer, view(source, post))).doesNotContain("id=\"wide-notice\"");
        assertThat(mark(writer, source, post, "GROUP", "", "").statusCode()).isEqualTo(403);

        // A group manager: group notices only, on the other boards of the group.
        assertThat(page(manager, view(source, post))).contains("id=\"wide-notice\"", "value=\"GROUP\"", ">그룹·전체 공지</button>")
                .doesNotContain("value=\"SITE\"");
        assertThat(mark(manager, source, post, "SITE", "", "").statusCode()).isEqualTo(403);
        assertThat(location(mark(manager, source, post, "GROUP", "", ""))).isEqualTo(view(source, post));
        assertThat(lastAudit("ARTICLE_GLOBAL_NOTICE").get("detail").toString()).contains("board=gnt_source", "scope=GROUP");
        assertThat(page(manager, view(source, post))).as("the button tells the scope").contains(">그룹 공지 중</button>");
        assertThat(list(sibling)).satisfies(inOrder("notice-row", "href=\"" + view(source, post) + "\"", "notice-mark", "모두 보세요"));
        // The app's list carries them too, with their own board.
        var app = com.jayway.jsonpath.JsonPath.parse(appCall("GET", "/api/v1/boards/gnt_sibling/articles", null, null).body());
        assertThat(app.read("$.globalNotices[0].boardCode", String.class)).isEqualTo("gnt_source");
        assertThat(app.read("$.globalNotices[0].article.id", Long.class)).isEqualTo(post);
        assertThat(appCall("GET", "/api/v1/boards/gnt_sibling/articles?field=TITLE&q=%EC%95%84%EB%AC%B4%EA%B1%B0%EB%82%98", null, null)
                .body()).contains("\"globalNotices\":[]");
        assertThat(list(elsewhere)).as("another group").doesNotContain("모두 보세요");
        assertThat(list(hiding)).as("the board hides them").doesNotContain("모두 보세요");
        assertThat(page(browser(), "/boards/gnt_sibling?field=TITLE&q=아무거나")).as("not while searching")
                .doesNotContain("모두 보세요");

        // An administrator: a site-wide notice on the boards they manage only; no group notice for a group they do not.
        assertThat(page(admin, view(source, post))).contains("value=\"SITE\"", "전체 공지(내가 관리하는 게시판)", "그룹 공지 중")
                .doesNotContain("value=\"GROUP\"");
        assertThat(mark(admin, source, post, "GROUP", "", "").statusCode()).isEqualTo(403);
        mark(admin, source, post, "SITE", "", "");
        assertThat(list(elsewhere)).contains("모두 보세요");
        assertThat(list(sibling)).as("a board the administrator does not manage").doesNotContain("모두 보세요");

        // A top administrator: every board, between the start and the end.
        assertThat(page(top, view(source, post))).contains("value=\"GROUP\"", "value=\"SITE\"")
                .doesNotContain("내가 관리하는 게시판");
        assertThat(page(top, view(source, reply))).doesNotContain("id=\"wide-notice\"");
        mark(top, source, post, "SITE", in(Duration.ofDays(1)), "");
        assertThat(list(elsewhere)).as("not before its start (scheduled)").doesNotContain("모두 보세요");
        mark(top, source, post, "SITE", in(Duration.ofDays(-1)), in(Duration.ofDays(1)));
        assertThat(list(elsewhere)).contains("모두 보세요");
        assertThat(list(sibling)).contains("모두 보세요");
        assertThat(page(top, view(source, post))).contains("전체 공지 중", "value=\"" + in(Duration.ofDays(1)).substring(0, 10));
        mark(top, source, post, "SITE", in(Duration.ofDays(-2)), in(Duration.ofDays(-1)));
        assertThat(list(elsewhere)).as("after its end").doesNotContain("모두 보세요");
        assertThat(mark(top, source, post, "SITE", in(Duration.ofDays(2)), in(Duration.ofDays(1))).statusCode())
                .as("the end before the start").isEqualTo(409);

        long secret = write(top, staff, "운영진 전체 공지", "내용");
        mark(top, staff, secret, "SITE", "", "");
        assertThat(list(elsewhere)).as("a board the visitor may not list").doesNotContain("운영진 전체 공지");
        assertThat(page(top, "/boards/gnt_other")).contains("운영진 전체 공지");

        mark(top, staff, secret, "", "", "");
        mark(manager, source, post, "", "", "");
        assertThat(jdbcTemplate.queryForObject("SELECT notice_scope FROM articles WHERE id = ?", String.class, post)).isNull();
        assertThat(page(top, "/boards/gnt_other")).doesNotContain("운영진 전체 공지");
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
