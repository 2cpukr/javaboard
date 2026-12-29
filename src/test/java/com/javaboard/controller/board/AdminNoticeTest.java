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

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Administrators' notices (게시판 관리 → 공지): the board's list with a switch on first posts, marking and unmarking a
 * notice (shown above the members' list, audited as BOARD_NOTICE_UPDATE), never a reply, only with the boards menu.
 * Usernames start with "ntc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminNoticeTest extends BoardWebTest {

    private static final String ADMIN = "ntc-admin";
    private static final String TOP = "ntc-top";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("ntc-writer", "공지쓴이"));
        var hash = passwordEncoder.encode(PASSWORD);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User(ADMIN, hash)), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("ntc-no-menu", hash)), AdminRole.ADMIN));
        adminUserRepository.save(new AdminUser(userRepository.save(new User(TOP, hash)), AdminRole.SUPER_ADMIN));
        var group = openGroup("ntc_group", "공지 그룹");
        board = board(group, "ntc_board", "공지 게시판", true);
        board(openGroup("ntc_far", "먼 그룹"), "ntc_far_board", "먼 게시판", true);
    }

    private String path(long article) {
        return "/api/admin/boards/" + board.getId() + "/articles/" + article + "/notice";
    }

    /**
     * The board's own and the site-wide ones; the administrators' screen shows the board's own on every page. The post
     * made a notice also stays, numbered, where it was written (user decision 2026-12-26).
     */
    @Test
    void noticesStandAboveTheFirstPageOnly() throws Exception {
        var writer = member("ntc-writer");
        var paged = board(openGroup("ntc_pages", "쪽 그룹"), "ntc_pages", "쪽 게시판", true);
        long own = write(writer, paged, "이 게시판의 공지", "내용");
        for (int i = 1; i <= 7; i++) {
            write(writer, paged, "쪽을 채우는 글 " + i, "내용");
        }
        var list = "/boards/ntc_pages";
        var top = browser();
        login(top, TOP, PASSWORD);
        submitForm(top, list + "/" + own, list + "/" + own + "/notice", Map.of("notice", "true"));
        long wide = write(writer, board, "모든 게시판의 공지", "내용");
        var wideView = "/boards/ntc_board/" + wide;
        submitForm(top, wideView, wideView + "/global-notice", Map.of("scope", "SITE", "startsAt", "", "endsAt", ""));
        try {
            var place = "id=\"post-" + own + "\"";
            var above = "id=\"notice-" + own + "\"";
            for (var reader : new java.net.http.HttpClient[]{browser(), writer}) {
                assertThat(page(reader, list)).satisfies(inOrder("모든 게시판의 공지", "이 게시판의 공지", "쪽을 채우는 글 7", "쪽을 채우는 글 3"))
                        .contains(above, "<span class=\"sr-only\">전체 글</span> 8</span>").doesNotContain(place);
                assertThat(page(reader, list + "?page=2")).satisfies(inOrder("쪽을 채우는 글 2", "쪽을 채우는 글 1", place, "이 게시판의 공지"))
                        .doesNotContain("모든 게시판의 공지", above).as("like any post there").doesNotContain("notice-mark");
                assertThat(page(reader, list + "?q=" + java.net.URLEncoder.encode("게시판의", java.nio.charset.StandardCharsets.UTF_8)))
                        .as("found by a search").satisfies(inOrder(place, "notice-mark", "이 게시판의 공지"));
            }
            assertThat(page(top, "/admin/boards/" + paged.getId() + "/notices?page=2")).contains("이 게시판의 공지", "쪽을 채우는 글 1");
            var app = JsonPath.parse(appCall("GET", "/api/v1" + list + "/articles?page=2", null, null).body());
            assertThat(app.<java.util.List<?>>read("$.notices")).as("as its description says").isEmpty();
            assertThat(app.<java.util.List<Integer>>read("$.rows[*].id")).as("in its place").hasSize(3).endsWith((int) own);
        } finally {
            submitForm(top, wideView, wideView + "/global-notice", Map.of("scope", "", "startsAt", "", "endsAt", ""));
        }
    }

    /** User decision 2026-12-29: the same mark as in the board's list, wherever posts of several boards stand together. */
    @Test
    void theHomePagesBoxesAndTheNewestPostsMarkANotice() throws Exception {
        var writer = member("ntc-writer");
        var homes = board(openGroup("ntc_home", "첫 화면 공지 그룹"), "ntc_home", "첫 화면 공지 게시판", true);
        long post = write(writer, homes, "첫 화면에 알릴 글", "내용");
        write(writer, homes, "첫 화면의 보통 글", "내용");
        var top = browser();
        login(top, TOP, PASSWORD);
        siteSettings().set("home.rows", "recent\n" + homes.getCode());
        try {
            var marked = "title-notice[^>]*aria-label=\"공지\"[^>]*>\\s*<title>공지</title>\\s*<path[^>]*>\\s*</svg>\\s*<span\\s+class=\"post-title[^>]*>";
            assertThat(page(browser(), "/")).doesNotContainPattern(marked + "첫 화면에 알릴 글<");
            var view = "/boards/ntc_home/" + post;
            submitForm(top, view, view + "/notice", Map.of("notice", "true"));
            var home = page(browser(), "/");
            int box = home.indexOf("data-board=\"ntc_home\"");
            for (var list : new String[]{home.substring(home.indexOf("id=\"recent-posts\""), box), home.substring(box), page(browser(), "/recent")}) {
                assertThat(list).containsPattern(marked + "첫 화면에 알릴 글<").contains("첫 화면의 보통 글")
                        .doesNotContainPattern(marked + "첫 화면의 보통 글<");
            }
        } finally {
            siteSettings().set("home.rows", "");
        }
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
        assertThat(page(browser(), "/boards/ntc_board")).satisfies(inOrder("notice-row", "notice-mark", "aria-label=\"공지\"", "알릴 글"));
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

    /**
     * 전체 공지 on the same screen: a top administrator's site-wide notice, with an end and no start, shows above every
     * other board's list (as one set on the post), audited as BOARD_NOTICE_UPDATE; an end before the start is refused;
     * taken down again; never a reply.
     */
    @Test
    void administratorsMarkSiteWideNotices() throws Exception {
        var writer = member("ntc-writer");
        long post = write(writer, board, "모두 알릴 글", "내용");
        long reply = reply(writer, board, post, "전체 답글");
        var api = "/api/admin/boards/" + board.getId() + "/articles/" + post + "/siteNotice";

        var top = browser();
        login(top, TOP, PASSWORD);
        assertThat(page(top, "/admin/boards/" + board.getId() + "/notices"))
                .containsPattern("site-notice-edit[^>]*data-id=\"" + post + "\"")
                .doesNotContainPattern("site-notice-edit[^>]*data-id=\"" + reply + "\"");

        assertThat(sendJson("PUT", api, TOP, PASSWORD,
                "{\"siteNotice\":true,\"startsAt\":\"2026-12-31T10:00\",\"endsAt\":\"2026-12-30T10:00\"}").statusCode())
                .as("an end before the start").isEqualTo(409);
        var marked = sendJson("PUT", api, TOP, PASSWORD, "{\"siteNotice\":true,\"startsAt\":\"\",\"endsAt\":\"2099-12-31T18:00\"}");
        assertThat(marked.statusCode()).as(marked.body()).isEqualTo(200);
        assertThat(JsonPath.<Boolean>read(marked.body(), "$.siteNotice")).isTrue();
        assertThat(lastAudit("BOARD_NOTICE_UPDATE").get("detail").toString())
                .isEqualTo("username=" + TOP + ", board=ntc_board, scope=SITE");
        assertThat(page(member("ntc-writer"), "/boards/ntc_far_board")).contains("모두 알릴 글");
        assertThat(page(top, "/admin/boards/" + board.getId() + "/notices")).contains("site-notice-mark", "기간·해제",
                "data-ends=\"2099-12-31T18:00\"", "지금부터 ~ ");
        assertThat(jdbcTemplate.queryForObject("SELECT notice_ends_at IS NOT NULL AND notice_starts_at IS NULL FROM articles WHERE id = ?",
                Boolean.class, post)).isTrue();

        assertThat(sendJson("PUT", api, TOP, PASSWORD, "{\"siteNotice\":false}").statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT notice_scope FROM articles WHERE id = ?", String.class, post)).isNull();
        assertThat(page(member("ntc-writer"), "/boards/ntc_far_board")).doesNotContain("모두 알릴 글");

        assertThat(sendJson("PUT", "/api/admin/boards/" + board.getId() + "/articles/" + reply + "/siteNotice", TOP, PASSWORD,
                "{\"siteNotice\":true}").statusCode()).isEqualTo(409);
        assertThat(sendJson("PUT", api, "ntc-no-menu", PASSWORD, "{\"siteNotice\":true}").statusCode()).isEqualTo(403);
    }
}
