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
 * The site's 모음 opens nothing a board keeps, its managers neither reach nor are shown the admin area, nobody else changes it, and
 * only an author takes their post down. Usernames start with "sites-".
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
    void aManagerChangesItOnTheSiteAndNothingElse() throws Exception {
        long post = write(member("sites-writer"), open, "보안 사이트 글", "본문");
        managers(admin, "sites-one");
        var manager = member("sites-one");
        var stranger = member("sites-two");
        for (var path : List.of("", "/find", "/look", "/requests")) {
            assertThat(get(stranger, DESK + path).statusCode()).as(path).isEqualTo(404);
            assertThat(location(get(browser(), DESK + path))).as(path).startsWith("/login");
        }
        for (var sent : Map.<String, Map<String, String>>of(
                "/posts", Map.of("code", open.getCode(), "articleId", String.valueOf(post)), "/open", Map.of("open", "true"),
                "/dress", Map.of("title", "빼앗은 제목", "intro", "", "style", "LIST", "theme", ""),
                "/name", Map.of("title", "빼앗은 이름", "intro", ""), "/style", Map.of("style", "LIST"), "/theme", Map.of("theme", "nord"),
                "/footer", Map.of("content", "빼앗은 꼬리말"), "/pictures/banner/delete", Map.of()).entrySet()) {
            submitForm(stranger, "/my/profile", DESK + sent.getKey(), sent.getValue());
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_items WHERE collection_id IN (SELECT collection_id FROM site_collections)", Integer.class)).isZero();
        assertThat(page(admin, ADMIN_DESK + "/look")).contains("회원들이 남긴 좋은 글").doesNotContain("빼앗은");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collections WHERE member_id IS NULL AND is_open = FALSE "
                + "AND style = 'TILES' AND theme IS NULL", Integer.class)).as("as it was").isOne();

        openSite(manager, true);
        for (var path : List.of(DESK, DESK + "/find", DESK + "/look", DESK + "/requests", SITE)) {
            assertThat(page(manager, path)).as("no page names the admin area: " + path).doesNotContain("/admin");
        }
        assertThat(adminUsers.findByUser_Id(Long.valueOf(userId("sites-one")))).as("not made an administrator").isEmpty();
        assertThat(adminLoginRedirect(browser(), "sites-one", PASSWORD)).startsWith(ADMIN_LOGIN);
        assertThat(lastAudit("SITE_COLLECTION_MANAGE").get("detail").toString()).endsWith("opened");
        for (var path : List.of(ADMIN_LIST, ADMIN_DESK, "/admin/settings", "/admin/members", "/admin/boards")) {
            assertThat(get(manager, path).statusCode()).as(path).isIn(302, 403, 404);
        }
        assertThat(addManager(manager, "sites-two").statusCode()).isEqualTo(403);
        assertThat(removeManager(manager, "sites-one").statusCode()).isEqualTo(403);
        assertThat(postForm(manager, DESK + "/open", Map.of("open", "false")).statusCode()).as("no CSRF token").isEqualTo(403);
        assertThat(page(browser(), SITE)).as("still open").contains("아직 보여 줄 글이 없습니다.");
    }

    /** The menu is given like any other: without it nothing, to look at the list only, to manage it. */
    @Test
    void anotherAdministratorDoesWhatTheMenuPermissionAllows() throws Exception {
        long post = write(member("sites-writer"), open, "부관리자가 고를 글", "본문");
        managers(admin, "sites-two");
        var plain = administrator("sites-plain");
        try {
            for (var level : List.of("NONE", "READ")) {
                allowMenu(level);
                boolean reads = level.equals("READ");
                var list = get(plain, ADMIN_LIST);
                assertThat(list.statusCode()).as(level).isEqualTo(reads ? 200 : 403);
                if (reads) {
                    assertThat(list.body()).contains("보안지기둘", "admin-read-only");
                }
                assertThat(addManager(plain, "sites-reader").statusCode()).as(level).isEqualTo(403);
                assertThat(removeManager(plain, "sites-two").statusCode()).as(level).isEqualTo(403);
                assertThat(postForm(plain, ADMIN_LIST + "/open", Map.of("open", "true")).statusCode()).as(level).isEqualTo(403);
                assertThat(get(plain, ADMIN_DESK).statusCode()).as(level).isEqualTo(403);
                assertThat(postForm(plain, ADMIN_DESK + "/open", Map.of("open", "true")).statusCode()).as(level).isEqualTo(403);
            }
            assertThat(get(member("sites-reader"), DESK).statusCode()).as("not a manager").isEqualTo(404);

            allowMenu("MANAGE");
            assertThat(get(plain, SITE).statusCode()).as("looks at it closed").isEqualTo(200);
            pick(plain, open, post);
            openSite(plain, true);
            assertThat(page(browser(), SITE)).contains("부관리자가 고를 글");
            assertThat(lastAudit("SITE_COLLECTION_UPDATE").get("detail").toString()).contains("opened");
            assertThat(addManager(plain, "sites-reader").statusCode()).isEqualTo(204);
            assertThat(removeManager(plain, "sites-two").statusCode()).isEqualTo(204);
            assertThat(get(plain, "/admin/settings").statusCode()).as("nothing beyond the menu").isEqualTo(403);
        } finally {
            allowMenu("NONE");
        }
    }

    private void allowMenu(String level) throws Exception {
        var plain = adminUsers.findByUser_Id(Long.valueOf(userId("sites-plain"))).orElseThrow();
        assertThat(api(admin, "PUT", "/api/admin/users/" + plain.getId() + "/menu-permissions",
                "{\"menus\":{\"site-collections\":\"" + level + "\"}}").statusCode()).isEqualTo(200);
    }

    /** A super administrator has no sign-in on the site; an administrator registered there manages it as a member does. */
    @Test
    void anAdministratorManagesItOnTheSite() throws Exception {
        assertThat(addManager(admin, "sites-super").statusCode()).isEqualTo(404);
        managers(admin, "sites-plain");
        var onTheSite = member("sites-plain");
        openSite(onTheSite, true);
        assertThat(page(onTheSite, SITE)).contains("모음 관리").doesNotContain("/admin/site-collections");
        assertThat(get(administrator("sites-plain"), ADMIN_DESK).statusCode()).as("not from the admin area").isIn(302, 403, 404);
    }

    /** Of a post for members a visitor is told the title, who wrote it and where (user decision 2027-01-02). */
    @Test
    void aVisitorSeesTheTitleAloneOfAPostForMembers() throws Exception {
        var writer = member("sites-writer");
        long shown = write(writer, open, "사이트 공개 글", "사이트 공개 본문");
        long forMembers = write(writer, membersOnly, "사이트 회원 글", "사이트 회원 본문");
        long secret = write(writer, open, "사이트 비밀이 될 글", "사이트 비밀 본문");
        pick(admin, membersOnly, forMembers);
        pick(admin, open, shown);
        pick(admin, open, secret);
        openSite(admin, true);
        jdbcTemplate.update("UPDATE articles SET is_secret = true WHERE id = ?", secret);
        for (var style : List.of("TILES", "MAGAZINE", "LIST")) {
            press(admin, "/style", Map.of("style", style));
            var seen = page(browser(), SITE);
            assertThat(seen).as(style).contains("사이트 공개 본문", "사이트 회원 글", "사이트보안쓴이", "사이트 보안 회원 게시판",
                            "href=\"/login?next=" + post(membersOnly, forMembers) + "\" rel=\"nofollow\"")
                    .doesNotContain("사이트 회원 본문", "사이트 비밀", "더 있습니다", "href=\"" + post(membersOnly, forMembers));
            var tile = seen.substring(seen.lastIndexOf("<li", seen.lastIndexOf("사이트 회원 글")));
            assertThat(tile.substring(0, tile.indexOf("</li>"))).as("no day").doesNotContainPattern("\\d{4}-\\d{2}-\\d{2}");
        }
        var signingIn = browser();
        page(signingIn, "/login?next=" + post(membersOnly, forMembers));
        assertThat(loginRedirect(signingIn, "sites-reader", PASSWORD)).as("then to the post").isEqualTo(post(membersOnly, forMembers));
        assertThat(page(member("sites-reader"), SITE)).contains("사이트 회원 글", "사이트 회원 본문", "href=\"" + post(membersOnly, forMembers) + "\"")
                .doesNotContain("사이트 비밀", "/login?next=");
        assertThat(page(admin, ADMIN_DESK)).contains("비밀글입니다.", "안 보임").doesNotContain("사이트 비밀이 될 글", "사이트 비밀 본문");
        jdbcTemplate.update("DELETE FROM post_collection_items WHERE article_id = ?", secret);
        assertThat(pick(admin, open, secret)).contains("비밀글");

        allowCollection(open, false);
        try {
            assertThat(page(member("sites-reader"), SITE)).as("the board was taken off").doesNotContain("사이트 공개 글");
        } finally {
            allowCollection(open, true);
        }
    }

    /** Not put in at all; one whose board is closed to some later is gone without a word (user decision 2027-01-02). */
    @Test
    void aPostNotForEveryMemberIsNeverInIt() throws Exception {
        var fifth = collectedFrom("5", "sites_fifth", "사이트 보안 우수 게시판");
        jdbcTemplate.update("UPDATE users SET member_level = 5 WHERE username IN ('sites-one', 'sites-writer')");
        var writer = member("sites-writer");
        long high = write(writer, fifth, "사이트 우수 글", "사이트 우수 본문");
        long later = write(writer, membersOnly, "나중에 막힐 글", "나중에 막힐 본문");
        managers(admin, "sites-one");
        var manager = member("sites-one");
        assertThat(page(manager, DESK + "/find?period=ALL")).contains("나중에 막힐 글").doesNotContain("사이트 우수 글", "value=\"sites_fifth\"");
        assertThat(pick(manager, fifth, high)).contains("실린 글 <span>0</span>", "모든 회원이 읽을 수 있는 게시판");
        pick(manager, membersOnly, later);
        openSite(manager, true);
        readableFrom(membersOnly, "5");
        try {
            for (var client : List.of(browser(), member("sites-reader"), manager)) {
                assertThat(page(client, SITE)).contains("아직 보여 줄 글이 없습니다.").doesNotContain("나중에 막힐", "더 있습니다", "볼 수 없는 글");
            }
            assertThat(page(manager, DESK)).as("its managers see why").contains("나중에 막힐 글", "지금은 안 보임");
        } finally {
            readableFrom(membersOnly, "2");
        }
    }

    /** As the boards give it: only while the post stands in the open 모음. */
    @Test
    void itsCommentsAreForMembers() throws Exception {
        long shown = write(member("sites-writer"), open, "사이트 댓글 글", "사이트 공개 본문");
        pick(admin, open, shown);
        openSite(admin, true);
        var comments = post(open, shown);
        submitForm(member("sites-reader"), comments, comments + "/comments", Map.of("content", "회원만 볼 댓글"));
        assertThat(page(browser(), comments)).contains("사이트 공개 본문", "로그인하면").doesNotContain("회원만 볼 댓글");
        assertThat(page(member("sites-reader"), comments)).contains("회원만 볼 댓글");
        openSite(admin, false);
        assertThat(page(browser(), comments)).as("closed: as the board has it").contains("회원만 볼 댓글");
    }

    /** The chosen answer shown under a question is a comment too. */
    @Test
    void theChosenAnswerOfAQuestionInItIsForMembers() throws Exception {
        var asking = collected(groupRepository.findById(open.getGroup().getId()).orElseThrow(), "sites_qna", "사이트 보안 질문");
        jdbcTemplate.update("UPDATE boards SET skin = 'qna' WHERE id = ?", asking.getId());
        var writer = member("sites-writer");
        long question = write(writer, asking, "모음의 질문", "사이트 질문 본문");
        var address = post(asking, question);
        submitForm(member("sites-reader"), address, address + "/comments", Map.of("content", "사이트 채택 답변"));
        var answer = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, question);
        submitForm(writer, address, address + "/answer", Map.of("commentId", String.valueOf(answer)));
        assertThat(page(browser(), address)).as("in no collection").contains("사이트 채택 답변");
        pick(admin, asking, question);
        openSite(admin, true);
        assertThat(page(browser(), address)).contains("사이트 질문 본문", "로그인하면").doesNotContain("사이트 채택 답변");
        assertThat(page(member("sites-reader"), address)).contains("사이트 채택 답변");
    }

    @Test
    void onlyTheAuthorTakesAPostDown() throws Exception {
        long post = write(member("sites-writer"), open, "남이 못 내리는 글", "본문");
        pick(admin, open, post);
        openSite(admin, true);
        var fields = Map.of("board", open.getCode(), "id", String.valueOf(post));
        var stranger = member("sites-reader");
        submitForm(stranger, "/my/profile", "/my/moum/takedown", fields);
        postForm(member("sites-writer"), "/my/moum/takedown", fields);
        assertThat(location(submitForm(browser(), "/login", "/my/moum/takedown", fields))).startsWith("/login");
        assertThat(page(browser(), SITE)).contains("남이 못 내리는 글");
        takeDown(member("sites-writer"), open, post);
        submitForm(stranger, "/my/profile", "/my/moum/allow", fields);
        assertThat(pick(admin, open, post)).as("not even a super administrator").contains("글쓴이가 내린 글입니다");
    }

    @Test
    void whatAManagerWritesIsCleaned() throws Exception {
        long post = write(member("sites-writer"), open, "꼬리말 보안 글", "본문");
        press(admin, "/name", Map.of("title", "<b>보안</b> 꼬리말", "intro", ""));
        pick(admin, open, post);
        openSite(admin, true);
        submitForm(admin, desk(admin) + "/look", desk(admin) + "/footer",
                Map.of("content", "<script>alert(1)</script><a href=\"javascript:alert(1)\">꼬리</a>"));
        assertThat(page(browser(), SITE)).contains("&lt;b&gt;보안&lt;/b&gt; 꼬리말")
                .doesNotContain("<b>보안</b>", "<script>alert(1)", "href=\"javascript:");
        assertThat(submitForm(admin, desk(admin) + "/look", desk(admin) + "/theme/address", Map.of("url", "http://127.0.0.1:" + port + "/")).statusCode())
                .isEqualTo(302);
        assertThat(get(browser(), SITE + "x1y2").statusCode()).isEqualTo(404);
    }
}
