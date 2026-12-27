package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.service.collection.SiteCollectionSwitch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A site collection opens nothing a board keeps, a manager changes only their own and neither reaches nor is shown the
 * admin area, only an author takes their post down, and only super administrators make collections. Usernames start with "sites-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteCollectionSecurityTest extends SiteCollectionWebTest {

    private Board open;
    private Board membersOnly;
    private HttpClient admin;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("sites-one", "보안지기하나", "sites-two", "보안지기둘", "sites-writer", "사이트보안쓴이", "sites-reader", "사이트보안독자",
                "sites-plain", "보안일반관리"));
        open = collected(openGroup("sites_group", "사이트 보안 그룹"), "sites_open", "사이트 보안 게시판");
        membersOnly = collectedFrom("2", "sites_members", "사이트 보안 회원 게시판");
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        admin = superAdministrator("sites-super");
        adminUsers.save(new AdminUser(userRepository.findByUsername("sites-plain").orElseThrow(), AdminRole.ADMIN));
    }

    @Test
    void aManagerChangesOnlyTheirOwn() throws Exception {
        long post = write(member("sites-writer"), open, "보안 사이트 글", "본문");
        long mine = make(admin, "보안 하나", "sites-one");
        long other = make(admin, "보안 둘", "sites-two");
        var manager = member("sites-one");
        var items = "SELECT COUNT(*) FROM post_collection_items i JOIN site_collections s ON s.collection_id = i.collection_id WHERE s.id = ?";
        for (var path : List.of("", "/find", "/look", "/requests")) {
            assertThat(get(manager, desk(manager, other) + path).statusCode()).as(path).isEqualTo(404);
        }
        for (var sent : Map.<String, Map<String, String>>of(
                "/posts", Map.of("code", open.getCode(), "articleId", String.valueOf(post)), "/open", Map.of("open", "true"),
                "/dress", Map.of("title", "빼앗은 제목", "intro", "", "style", "LIST", "theme", ""),
                "/name", Map.of("title", "빼앗은 이름", "intro", ""), "/style", Map.of("style", "LIST"), "/theme", Map.of("theme", "nord"),
                "/footer", Map.of("content", "빼앗은 꼬리말"), "/pictures/banner/delete", Map.of()).entrySet()) {
            submitForm(manager, desk(manager, mine), desk(manager, other) + sent.getKey(), sent.getValue());
        }
        assertThat(jdbcTemplate.queryForObject(items, Integer.class, other)).isZero();
        assertThat(page(admin, desk(admin, other) + "/look")).contains("보안 둘").doesNotContain("빼앗은");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collections c JOIN site_collections s ON s.collection_id = c.id "
                + "WHERE s.id = ? AND c.style = 'TILES' AND c.theme IS NULL", Integer.class, other)).as("as it was made").isOne();
        assertThat(get(browser(), siteAddress(other)).statusCode()).as("not opened").isEqualTo(404);
        assertThat(get(manager, siteAddress(other)).statusCode()).as("closed for another manager").isEqualTo(404);

        openSite(manager, mine, true);
        for (var path : List.of("", "/find", "/look", "/requests")) {
            assertThat(page(manager, desk(manager, mine) + path)).as("no page names the admin area: " + path).doesNotContain("/admin");
        }
        assertThat(adminUsers.findByUser_Id(Long.valueOf(userId("sites-one")))).as("not made an administrator").isEmpty();
        assertThat(adminLoginRedirect(browser(), "sites-one", PASSWORD)).startsWith(ADMIN_LOGIN);
        assertThat(lastAudit("SITE_COLLECTION_MANAGE").get("detail").toString()).contains("collection=" + mine + ", opened");
        for (var path : List.of("/admin/site-collections", "/admin/site-collections/" + mine, "/admin/settings", "/admin/members", "/admin/boards")) {
            assertThat(get(manager, path).statusCode()).as(path).isIn(302, 403, 404);
        }
        assertThat(api(manager, "POST", API, "{\"title\":\"몰래\",\"manager\":null}").statusCode()).isEqualTo(403);
        assertThat(api(manager, "GET", API + "/managers?q=sites-two", null).statusCode()).isEqualTo(403);
        assertThat(api(manager, "DELETE", API + "/" + other, null).statusCode()).isEqualTo(403);
        assertThat(postForm(manager, desk(manager, mine) + "/open", Map.of("open", "true")).statusCode()).as("no CSRF token").isEqualTo(403);
    }

    /** The menu is given like any other: without it nothing, to look at the list only, to manage every collection. */
    @Test
    void anotherAdministratorDoesWhatTheMenuPermissionAllows() throws Exception {
        long post = write(member("sites-writer"), open, "부관리자가 고를 글", "본문");
        long id = make(admin, "보안 관리자", null);
        var plain = administrator("sites-plain");
        try {
            for (var level : List.of("NONE", "READ")) {
                allow(level);
                boolean reads = level.equals("READ");
                var list = get(plain, "/admin/site-collections");
                assertThat(list.statusCode()).as(level).isEqualTo(reads ? 200 : 403);
                if (reads) {
                    assertThat(list.body()).contains("보안 관리자", "admin-read-only");
                }
                assertThat(api(plain, "PUT", API + "/" + id + "/manager", "{\"manager\":\"sites-reader\"}").statusCode()).as(level).isEqualTo(403);
                assertThat(api(plain, "POST", API, "{\"title\":\"몰래\",\"manager\":\"sites-reader\"}").statusCode()).as(level).isEqualTo(403);
                assertThat(api(plain, "DELETE", API + "/" + id, null).statusCode()).as(level).isEqualTo(403);
                assertThat(api(plain, "GET", API + "/managers?q=sites-reader", null).statusCode()).as("finds no member: " + level).isEqualTo(403);
                assertThat(get(plain, desk(plain, id)).statusCode()).as(level).isEqualTo(403);
                assertThat(postForm(plain, desk(plain, id) + "/open", Map.of("open", "true")).statusCode()).as(level).isEqualTo(403);
            }
            assertThat(get(member("sites-reader"), "/my/site-collections").statusCode()).as("manages none").isEqualTo(404);

            allow("MANAGE");
            assertThat(get(plain, siteAddress(id)).statusCode()).as("looks at a closed one").isEqualTo(200);
            pick(plain, id, open, post);
            openSite(plain, id, true);
            assertThat(page(browser(), siteAddress(id))).contains("부관리자가 고를 글");
            assertThat(lastAudit("SITE_COLLECTION_UPDATE").get("detail").toString()).contains("sites-plain", "opened");
            assertThat(api(plain, "GET", API + "/managers?q=sites-reader", null).body()).contains("사이트보안독자");
            assertThat(api(plain, "PUT", API + "/" + id + "/manager", "{\"manager\":\"sites-reader\"}").statusCode()).isEqualTo(204);
            long made = make(plain, "부관리자가 만든 모음", null);
            assertThat(api(plain, "DELETE", API + "/" + made, null).statusCode()).isEqualTo(204);
            assertThat(get(plain, "/admin/settings").statusCode()).as("nothing beyond the menu").isEqualTo(403);
        } finally {
            allow("NONE");
            api(admin, "DELETE", API + "/" + id, null);
        }
    }

    private void allow(String level) throws Exception {
        var plain = adminUsers.findByUser_Id(Long.valueOf(userId("sites-plain"))).orElseThrow();
        assertThat(api(admin, "PUT", "/api/admin/users/" + plain.getId() + "/menu-permissions",
                "{\"menus\":{\"site-collections\":\"" + level + "\"}}").statusCode()).isEqualTo(200);
    }

    /** A super administrator has no sign-in on the site; an administrator registered there manages one as a member does. */
    @Test
    void anAdministratorManagesOneOnTheSite() throws Exception {
        long id = make(admin, "보안 관리자의 모음", null);
        assertThat(api(admin, "GET", API + "/managers?q=sites-super", null).body()).isEqualTo("[]");
        assertThat(api(admin, "PUT", API + "/" + id + "/manager", "{\"manager\":\"sites-super\"}").statusCode()).isEqualTo(404);
        assertThat(api(admin, "PUT", API + "/" + id + "/manager", "{\"manager\":\"sites-plain\"}").statusCode()).isEqualTo(204);
        var onTheSite = member("sites-plain");
        openSite(onTheSite, id, true);
        assertThat(page(onTheSite, siteAddress(id))).contains("모음 관리");
        var plain = administrator("sites-plain");
        assertThat(get(plain, desk(plain, id)).statusCode()).as("not from the admin area").isIn(302, 403, 404);
    }

    @Test
    void itShowsOnlyWhatTheViewerMayRead() throws Exception {
        var writer = member("sites-writer");
        long shown = write(writer, open, "사이트 공개 글", "사이트 공개 본문");
        long hidden = write(writer, membersOnly, "사이트 회원 글", "사이트 회원 본문");
        long secret = write(writer, open, "사이트 비밀이 될 글", "사이트 비밀 본문");
        long id = make(admin, "보안 보기", null);
        pick(admin, id, open, shown);
        pick(admin, id, membersOnly, hidden);
        pick(admin, id, open, secret);
        openSite(admin, id, true);
        var address = siteAddress(id);
        jdbcTemplate.update("UPDATE articles SET is_secret = true WHERE id = ?", secret);
        for (var path : List.of(address, "/site-collections")) {
            assertThat(page(browser(), path)).as(path).contains("보안 보기")
                    .doesNotContain("사이트 회원 글", "사이트 회원 본문", "사이트 비밀이", "사이트 비밀 본문");
        }
        assertThat(page(browser(), address)).contains("사이트 공개 글");
        assertThat(page(member("sites-reader"), address)).contains("사이트 회원 글").doesNotContain("사이트 비밀이");
        assertThat(page(admin, desk(admin, id))).contains("비밀글입니다.", "안 보임").doesNotContain("사이트 비밀이 될 글", "사이트 비밀 본문");
        allowCollection(open, false);
        try {
            assertThat(page(member("sites-reader"), address)).as("the board was taken off").doesNotContain("사이트 공개 글");
        } finally {
            allowCollection(open, true);
        }
        jdbcTemplate.update("DELETE FROM post_collection_items WHERE article_id = ?", secret);
        assertThat(pick(admin, id, open, secret)).contains("비밀글");

        var comments = post(open, shown);
        submitForm(member("sites-reader"), comments, comments + "/comments", Map.of("content", "회원만 볼 댓글"));
        assertThat(page(browser(), comments)).contains("사이트 공개 본문", "로그인하면").doesNotContain("회원만 볼 댓글");
        assertThat(page(member("sites-reader"), comments)).contains("회원만 볼 댓글");
        openSite(admin, id, false);
        assertThat(page(browser(), comments)).as("closed: as the board has it").contains("회원만 볼 댓글");
    }

    /** The chosen answer shown under a question is a comment too. */
    @Test
    void theChosenAnswerOfAQuestionInItIsForMembers() throws Exception {
        var asking = collected(groupRepository.findById(open.getGroup().getId()).orElseThrow(), "sites_qna", "사이트 보안 질문");
        jdbcTemplate.update("UPDATE boards SET skin = 'qna' WHERE id = ?", asking.getId());
        var writer = member("sites-writer");
        long question = write(writer, asking, "사이트 모음의 질문", "사이트 질문 본문");
        var address = post(asking, question);
        submitForm(member("sites-reader"), address, address + "/comments", Map.of("content", "사이트 채택 답변"));
        var answer = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, question);
        submitForm(writer, address, address + "/answer", Map.of("commentId", String.valueOf(answer)));
        assertThat(page(browser(), address)).as("in no collection").contains("사이트 채택 답변");
        long id = make(admin, "보안 질문 모음", null);
        pick(admin, id, asking, question);
        openSite(admin, id, true);
        assertThat(page(browser(), address)).contains("사이트 질문 본문", "로그인하면").doesNotContain("사이트 채택 답변");
        assertThat(page(member("sites-reader"), address)).contains("사이트 채택 답변");
    }

    @Test
    void onlyTheAuthorTakesAPostDown() throws Exception {
        long post = write(member("sites-writer"), open, "남이 못 내리는 글", "본문");
        long id = make(admin, "보안 내림", null);
        pick(admin, id, open, post);
        openSite(admin, id, true);
        var fields = Map.of("board", open.getCode(), "id", String.valueOf(post));
        var stranger = member("sites-reader");
        submitForm(stranger, "/my/profile", "/my/site-collections/takedown", fields);
        postForm(member("sites-writer"), "/my/site-collections/takedown", fields);
        assertThat(location(submitForm(browser(), "/login", "/my/site-collections/takedown", fields))).startsWith("/login");
        assertThat(page(browser(), siteAddress(id))).contains("남이 못 내리는 글");
        takeDown(member("sites-writer"), open, post);
        submitForm(stranger, "/my/profile", "/my/site-collections/allow", fields);
        assertThat(pick(admin, id, open, post)).as("not even a super administrator").contains("글쓴이가 내린 글입니다");
    }

    @Test
    void whatAManagerWritesIsCleaned() throws Exception {
        long post = write(member("sites-writer"), open, "꼬리말 보안 글", "본문");
        long id = make(admin, "<b>보안</b> 꼬리말", null);
        pick(admin, id, open, post);
        openSite(admin, id, true);
        submitForm(admin, desk(admin, id) + "/look", desk(admin, id) + "/footer",
                Map.of("content", "<script>alert(1)</script><a href=\"javascript:alert(1)\">꼬리</a>"));
        assertThat(page(browser(), siteAddress(id))).contains("&lt;b&gt;보안&lt;/b&gt; 꼬리말")
                .doesNotContain("<b>보안</b>", "<script>alert(1)", "href=\"javascript:");
        assertThat(submitForm(admin, desk(admin, id) + "/look", desk(admin, id) + "/theme/address", Map.of("url", "http://127.0.0.1:" + port + "/")).statusCode())
                .isEqualTo(302);
        assertThat(get(browser(), siteAddress(id) + "x").statusCode()).isEqualTo(404);
    }
}
