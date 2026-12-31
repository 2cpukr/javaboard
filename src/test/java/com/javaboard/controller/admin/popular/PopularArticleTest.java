package com.javaboard.controller.admin.popular;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Popular posts: a post of a board taking part is registered as soon as its recommends or views reach the board's
 * criteria (never notices, secret posts or posts of 1:1 문의 boards; replies may be), saving a board's criteria
 * registers the posts already over them, administrators remove (block) and put back entries on 인기글, and an entry
 * goes with its post and moves with it. Usernames start with "hot-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PopularArticleTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    private BoardGroup group;
    private Board main;
    private Board inquiry;
    private Board plain;
    private Board moved;

    @BeforeAll
    void seed() {
        members(Map.of("hot-writer", "인기글쓴이", "hot-fan1", "인기팬하나", "hot-fan2", "인기팬둘", "hot-manager", "인기지기"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("hot-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        group = openGroup("hot_group", "인기 그룹");
        main = board(group, "hot_main", "인기 게시판", true);
        inquiry = board(group, "hot_inquiry", "인기 문의", true);
        plain = board(group, "hot_plain", "인기 안 씀", true);
        moved = board(group, "hot_moved", "인기 이동", true);
        jdbcTemplate.update("UPDATE boards SET use_recommend = true, popular_enabled = true, popular_min_recommends = 2, "
                + "popular_min_views = 3 WHERE id IN (?, ?, ?)", main.getId(), inquiry.getId(), moved.getId());
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", inquiry.getId());
        for (var board : List.of(main, moved)) {
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("hot-manager"));
            grantDefaults("BOARD", board.getId());
        }
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private void views(long article, int count) {
        jdbcTemplate.update("UPDATE articles SET view_count = ? WHERE id = ?", count, article);
    }

    private int readers;

    /** A new visitor reads the post once (one counted view). */
    private void read(Board board, long article) throws Exception {
        pageAsVisitor("Mozilla/5.0 popular-reader-" + ++readers, post(board, article));
    }

    private void recommend(String username, Board board, long article) throws Exception {
        submitForm(member(username), post(board, article), post(board, article) + "/vote", Map.of("type", "UP"));
    }

    private List<Map<String, Object>> entries(long article) {
        return jdbcTemplate.queryForList("SELECT board_id, reason, blocked_at FROM popular_articles "
                + "WHERE article_id = ?", article);
    }

    private HttpClient admin() throws Exception {
        var client = browser();
        login(client, "hot-admin", PASSWORD);
        return client;
    }

    private Long entryId(long article) {
        return jdbcTemplate.queryForObject("SELECT id FROM popular_articles WHERE article_id = ?", Long.class, article);
    }

    @Test
    void viewsAndRecommendsRegisterAPostAtOnceButNeverNoticesSecretPostsOrInquiries() throws Exception {
        var writer = member("hot-writer");
        long viewed = write(writer, main, "조회 인기글", "본문");
        views(viewed, 1);
        read(main, viewed);
        assertThat(entries(viewed)).isEmpty();
        read(main, viewed);
        assertThat(entries(viewed)).singleElement().satisfies(entry -> assertThat(entry)
                .containsEntry("REASON", "VIEW").containsEntry("BOARD_ID", main.getId()));

        long recommended = write(writer, main, "추천 인기글", "본문");
        recommend("hot-fan1", main, recommended);
        assertThat(entries(recommended)).isEmpty();
        recommend("hot-fan2", main, recommended);
        assertThat(entries(recommended)).singleElement().satisfies(entry -> assertThat(entry).containsEntry("REASON", "RECOMMEND"));

        long reply = reply(writer, main, viewed, "답글 인기글");
        views(reply, 2);
        read(main, reply);
        assertThat(entries(reply)).hasSize(1);

        long notice = write(writer, main, "공지 인기글", "본문");
        long secret = write(writer, main, "비밀 인기글", "본문");
        jdbcTemplate.update("UPDATE articles SET is_notice = true WHERE id = ?", notice);
        jdbcTemplate.update("UPDATE articles SET is_secret = true WHERE id = ?", secret);
        long asked = write(writer, inquiry, "문의 인기글", "본문");
        long elsewhere = write(writer, plain, "안 쓰는 게시판 글", "본문");
        for (long article : List.of(notice, secret, asked, elsewhere)) {
            views(article, 10);
        }
        read(main, notice);
        recommend("hot-fan1", main, notice);
        page(writer, post(main, secret));
        page(writer, post(inquiry, asked));
        read(plain, elsewhere);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM popular_articles WHERE article_id IN (?, ?, ?, ?)",
                Integer.class, notice, secret, asked, elsewhere)).isZero();
    }

    @Test
    void savingTheCriteriaRegistersPostsAlreadyOverThemAndNeedsOne() throws Exception {
        var settled = board(group, "hot_settled", "인기 나중", true);
        long busy = write(member("hot-writer"), settled, "이미 많이 본 글", "본문");
        long quiet = write(member("hot-writer"), settled, "조용한 글", "본문");
        views(busy, 50);
        var body = "{\"groupId\":" + group.getId() + ",\"name\":\"인기 나중\",\"pageRows\":5,"
                + "\"deletedCommentDisplay\":\"SHOW_TEXT\",\"sortOrder\":0,\"popularEnabled\":true,"
                + "\"popularMinRecommends\":0,\"popularMinViews\":%d}";

        var refused = sendJson("PUT", "/api/admin/boards/" + settled.getId(), "hot-admin", PASSWORD, body.formatted(0));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("인기글 추천 수나 조회 수를 하나 이상 입력하세요.");

        var saved = sendJson("PUT", "/api/admin/boards/" + settled.getId(), "hot-admin", PASSWORD, body.formatted(30));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(saved.body()).contains("\"popular\":{\"enabled\":true,\"minRecommends\":0,\"minViews\":30}");
        assertThat(entries(busy)).singleElement().satisfies(entry -> assertThat(entry).containsEntry("REASON", "VIEW"));
        assertThat(entries(quiet)).isEmpty();

        var boards = admin();
        assertThat(page(boards, "/admin/boards")).contains("class=\"popular-setting\"", "인기글 · 조회 30",
                "data-popular-min-views=\"30\"", "name=\"popularMinViews\"");
    }

    @Test
    void administratorsBlockAnEntryForGoodAndPutItBack() throws Exception {
        long article = write(member("hot-writer"), main, "차단할 인기글", "본문");
        views(article, 2);
        read(main, article);
        var id = entryId(article);
        var admin = admin();
        assertThat(page(admin, "/admin/popular-articles")).contains("차단할 인기글", "class=\"block-popular ",
                "href=\"/admin/popular-articles\"", "popular-articles-ui/popular-articles-");

        assertThat(sendJson("PUT", "/api/admin/popular-articles/" + id + "/block", "hot-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(entries(article)).singleElement().satisfies(entry -> assertThat(entry.get("BLOCKED_AT")).isNotNull());
        read(main, article);
        recommend("hot-fan1", main, article);
        assertThat(entries(article)).singleElement().satisfies(entry -> assertThat(entry.get("BLOCKED_AT")).isNotNull());
        assertThat(page(admin, "/admin/popular-articles?status=BLOCKED&board=" + main.getId()))
                .contains("차단할 인기글", "class=\"unblock-popular ");
        assertThat(page(admin, "/admin/popular-articles?status=ACTIVE")).doesNotContain("차단할 인기글");

        assertThat(sendJson("DELETE", "/api/admin/popular-articles/" + id + "/block", "hot-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(entries(article)).singleElement().satisfies(entry -> assertThat(entry.get("BLOCKED_AT")).isNull());
        assertThat(page(admin, "/admin/popular-articles?status=ACTIVE")).contains("차단할 인기글");
        assertThat(jdbcTemplate.queryForList("SELECT action FROM admin_audit_logs WHERE target_id = ?", String.class,
                String.valueOf(article))).contains("POPULAR_ARTICLE_BLOCK", "POPULAR_ARTICLE_UNBLOCK");
        assertThat(sendJson("PUT", "/api/admin/popular-articles/0/block", "hot-admin", PASSWORD, "").statusCode())
                .isEqualTo(404);
    }

    @Test
    void anEntryGoesWithItsPostAndAMoveCarriesItsBlock() throws Exception {
        var writer = member("hot-writer");
        long gone = write(writer, main, "지울 인기글", "본문");
        views(gone, 2);
        read(main, gone);
        assertThat(entries(gone)).hasSize(1);
        submitForm(writer, post(main, gone), post(main, gone) + "/delete", Map.of());
        assertThat(entries(gone)).isEmpty();

        long travelling = write(writer, main, "옮길 인기글", "본문");
        views(travelling, 2);
        read(main, travelling);
        sendJson("PUT", "/api/admin/popular-articles/" + entryId(travelling) + "/block", "hot-admin", PASSWORD, "");
        var path = post(main, travelling) + "/copy";
        var response = submitForm(member("hot-manager"), path, path, Map.of("target", moved.getCode(), "move", "true"));
        long copy = postId(response);
        assertThat(entries(travelling)).isEmpty();
        assertThat(entries(copy)).singleElement().satisfies(entry -> {
            assertThat(entry).containsEntry("BOARD_ID", moved.getId()).containsEntry("REASON", "VIEW");
            assertThat(entry.get("BLOCKED_AT")).as("the block goes along").isNotNull();
        });
    }
}
