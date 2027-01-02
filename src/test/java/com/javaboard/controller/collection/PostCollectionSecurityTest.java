package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.collection.CollectionSwitch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A collection opens nothing its boards keep: posts, pictures and comments follow the board's permissions at the moment
 * they are looked at, nobody changes another's collection, and what a member sends is cleaned. Usernames start with "pcs-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostCollectionSecurityTest extends CollectionWebTest {

    @Autowired
    BoardPointSettingsRepository pointSettings;

    private Board open;
    private Board members;

    @BeforeAll
    void seed() {
        members(Map.of("pcs-writer", "모음보안쓴이", "pcs-reader", "모음보안독자", "pcs-comments", "모음댓글주인", "pcs-gone", "모음떠난이",
                "pcs-footer", "모음보안꼬리"));
        open = collected(openGroup("pcs_group", "모음 보안 그룹"), "pcs_open", "모음 보안 게시판");
        members = collectedFrom("2", "pcs_members", "모음 보안 회원 게시판");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    @Test
    void aPostTheViewerMayNotReadShowsNothingOfItself() throws Exception {
        var writer = member("pcs-writer");
        long shown = write(writer, open, "보안 공개 글", "보안 공개 본문");
        long hidden = write(writer, members, "보안 회원 글", "보안 회원 본문");
        long secret = write(writer, open, "보안 비밀이 될 글", "보안 비밀 본문");
        for (var post : List.of(shown, secret)) {
            put(writer, open, post);
        }
        put(writer, members, hidden);
        open(writer, true);
        var address = address("pcs-writer");
        var visitor = browser();
        assertThat(page(visitor, address)).contains("보안 공개 글", "보안 비밀이 될 글", "보안 회원 글", "/login?next=" + address + "/" + hidden)
                .as("of a post for members the title alone").doesNotContain("보안 회원 본문");
        var refused = get(visitor, address + "/" + hidden);
        assertThat(location(refused)).as("signs in first").isEqualTo("/login?next=" + address + "/" + hidden);
        assertThat(refused.body()).doesNotContain("보안 회원");
        assertThat(page(member("pcs-reader"), address)).contains("보안 회원 글", "보안 회원 본문");

        jdbcTemplate.update("UPDATE articles SET is_secret = true WHERE id = ?", secret);
        for (var client : List.of(visitor, member("pcs-reader"))) {
            assertThat(page(client, address)).as("made secret later").doesNotContain("보안 비밀이 될 글", "보안 비밀 본문");
            assertThat(get(client, address + "/" + secret).statusCode()).isEqualTo(404);
        }
        assertThat(page(writer, address)).contains("보안 비밀이 될 글", "나만");
        jdbcTemplate.update("DELETE FROM post_collection_items WHERE article_id = ?", secret);
        assertThat(page(writer, post(open, secret))).doesNotContain("모음넣기");
        assertThat(location(submitForm(writer, MINE, MINE + "/posts", Map.of("board", open.getCode(), "id", String.valueOf(secret)))))
                .startsWith(post(open, secret));
        assertThat(inCollection(secret)).as("a secret post cannot be put in").isZero();

        allowCollection(open, false);
        try {
            assertThat(page(visitor, address)).as("the board was taken off").doesNotContain("보안 공개 글");
            assertThat(get(visitor, address + "/" + shown).statusCode()).isEqualTo(404);
            assertThat(page(writer, MINE)).contains("보안 공개 글", "게시판이 꺼 두어 안 보임");
        } finally {
            allowCollection(open, true);
        }
        assertThat(page(visitor, address)).contains("보안 공개 글");

        siteSettings().put(CollectionSwitch.KEY, "false");
        try {
            assertThat(get(visitor, address).statusCode()).isEqualTo(404);
            assertThat(get(writer, address).statusCode()).isEqualTo(404);
            assertThat(get(visitor, address + "/" + shown).statusCode()).isEqualTo(404);
        } finally {
            siteSettings().put(CollectionSwitch.KEY, "true");
        }
        assertThat(page(visitor, address)).contains("보안 공개 글");
    }

    /** One whose board is closed to some later is gone without a word (user decision 2027-01-02). */
    @Test
    void aPostNotForEveryMemberIsShownToNobody() throws Exception {
        var writer = member("pcs-writer");
        long post = write(writer, members, "나중에 레벨로 막힐 글", "나중에 막힐 본문");
        put(writer, members, post);
        open(writer, true);
        var address = address("pcs-writer");
        assertThat(page(browser(), address)).contains("나중에 레벨로 막힐 글");
        readableFrom(members, "5");
        try {
            for (var client : List.of(browser(), member("pcs-reader"), writer)) {
                assertThat(page(client, address)).doesNotContain("나중에 레벨로 막힐 글", "더 있습니다", "볼 수 없는 글");
            }
            assertThat(get(member("pcs-reader"), address + "/" + post).statusCode()).isEqualTo(404);
        } finally {
            readableFrom(members, "2");
        }
    }

    /** Opening it costs as before; its title, text and picture show to members like any other's, the title alone to a visitor. */
    @Test
    void aPostThatTakesPointsShowsToMembersLikeAnyOther() throws Exception {
        var writer = member("pcs-writer");
        siteSettings().put("point.enabled", "true");
        long post = write(writer, open, "포인트 드는 글", "포인트 드는 본문");
        put(writer, open, post);
        open(writer, true);
        var address = address("pcs-writer");
        var charge = new BoardPointSettings(open.getId());
        charge.change(true, 0, -5, 0, 0, 0, 0);
        pointSettings.save(charge);
        try {
            assertThat(page(member("pcs-reader"), address)).contains("포인트 드는 글", "포인트 드는 본문").doesNotContain("/login?next=");
            assertThat(page(browser(), address)).contains("포인트 드는 글", "/login?next=" + address + "/" + post).doesNotContain("포인트 드는 본문");
        } finally {
            pointSettings.deleteById(open.getId());
            siteSettings().put("point.enabled", "false");
        }
    }

    /** "모음 바로가기" in the menu of a nickname: signed in, and only while that member's own collection is open. */
    @Test
    void theNicknameMenuLeadsToAnOpenCollection() throws Exception {
        var writer = member("pcs-comments");
        long post = write(writer, open, "닉네임 메뉴 글", "본문");
        var there = "data-member-collection=\"";
        var reader = member("pcs-reader");
        open(writer, false);
        assertThat(page(reader, post(open, post))).doesNotContain(there);
        put(writer, open, post);
        open(writer, true);
        assertThat(page(reader, post(open, post))).contains(there + address("pcs-comments") + "\"");
        assertThat(page(browser(), post(open, post))).as("a visitor has no menu").doesNotContain(there);
        siteSettings().put(CollectionSwitch.KEY, "false");
        try {
            assertThat(page(reader, post(open, post))).as("off").doesNotContain(there);
        } finally {
            siteSettings().put(CollectionSwitch.KEY, "true");
        }
        open(writer, false);
        assertThat(page(reader, post(open, post))).as("closed").doesNotContain(there);
    }

    private int inCollection(long article) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_items WHERE article_id = ?", Integer.class, article);
    }

    @Test
    void onlyTheMemberChangesTheirCollection() throws Exception {
        var writer = member("pcs-writer");
        long post = write(writer, open, "남이 못 건드리는 글", "본문");
        var reader = member("pcs-reader");
        submitForm(reader, MINE, MINE + "/posts", Map.of("board", open.getCode(), "id", String.valueOf(post)));
        assertThat(submitForm(reader, MINE + "/add", MINE + "/add", Map.of("board", open.getCode(), "id", String.valueOf(post))).body())
                .doesNotContain("남이 못 건드리는 글");
        assertThat(inCollection(post)).as("not their post").isZero();
        put(writer, open, post);
        submitForm(reader, MINE, MINE + "/posts/" + post + "/delete", Map.of());
        submitForm(reader, MINE, MINE + "/posts/" + post + "/move", Map.of("to", "DOWN"));
        assertThat(inCollection(post)).isEqualTo(1);
        assertThat(location(get(browser(), MINE))).startsWith("/login");
        assertThat(get(browser(), "/moum/theme?c=" + "0".repeat(6) + "%7Dbody").statusCode()).as("nothing but colours").isEqualTo(404);
        assertThat(submitForm(reader, LOOK, MINE + "/theme/colors", Map.of("colors", "red;}body{")).statusCode()).isEqualTo(400);
    }

    @Test
    void commentsOfAPostInAnOpenCollectionAreForMembers() throws Exception {
        var writer = member("pcs-comments");
        long post = write(writer, open, "댓글 숨길 글", "본문");
        long other = write(writer, open, "모음에 없는 글", "본문");
        for (var id : List.of(post, other)) {
            submitForm(writer, post(open, id), post(open, id) + "/comments", Map.of("content", "숨을 댓글 내용"));
        }
        put(writer, open, post);
        var visitor = browser();
        assertThat(page(visitor, post(open, post))).as("the collection is closed").contains("숨을 댓글 내용");
        open(writer, true);
        var address = address("pcs-comments") + "/" + post;
        for (var path : List.of(post(open, post), address)) {
            assertThat(page(visitor, path)).contains("로그인하면 댓글 1개를 볼 수 있습니다", "회원이면 댓글을 읽고 쓸 수 있습니다.", "href=\"/register\"")
                    .doesNotContain("숨을 댓글 내용", "id=\"comment-form\"");
            assertThat(page(member("pcs-reader"), path)).contains("숨을 댓글 내용", "id=\"comment-form\"")
                    .doesNotContain("로그인하면 댓글");
        }
        assertThat(page(visitor, post(open, other))).as("a post in no collection").contains("숨을 댓글 내용");
        assertThat(appCall("GET", "/api/v1/boards/pcs_open/articles/" + post, null, null).body()).doesNotContain("숨을 댓글 내용");
        assertThat(appCall("GET", "/api/v1/boards/pcs_open/articles/" + other, null, null).body()).contains("숨을 댓글 내용");
        open(writer, false);
        assertThat(page(visitor, post(open, post))).contains("숨을 댓글 내용");
    }

    @Test
    void aFooterIsCleanedLikeAPostAndShowsOwnPicturesOnly() throws Exception {
        var writer = member("pcs-footer");
        long post = write(writer, open, "꼬리말 보안 글", "본문");
        put(writer, open, post);
        open(writer, true);
        var address = address("pcs-footer");
        var uploaded = submitMultipart(writer, LOOK, MINE + "/footer/images", Map.of(), List.of(new Part("file", "a.png", "image/png", png(30, 20))),
                htmlRequest(MINE + "/footer/images").setHeader("Accept", "application/json"));
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(200);
        long mine = ((Number) com.jayway.jsonpath.JsonPath.read(uploaded.body(), "$.id")).longValue();
        assertThat(get(browser(), "/moum/images/" + mine).statusCode()).as("not saved yet").isEqualTo(404);
        assertThat(get(writer, "/moum/images/" + mine).statusCode()).isEqualTo(200);

        var doc = """
                {"type":"doc","content":[{"type":"paragraph","content":[
                {"type":"text","text":"<script>alert(1)</script>"},
                {"type":"text","text":"내 주소","marks":[{"type":"link","attrs":{"href":"https://example.com/me"}}]},
                {"type":"text","text":"나쁜 주소","marks":[{"type":"link","attrs":{"href":"javascript:alert(1)"}}]}]},
                {"type":"image","attrs":{"id":%d,"width":30,"height":20}},{"type":"image","attrs":{"id":%d}}]}""".formatted(mine, mine + 1000);
        submitForm(writer, LOOK, MINE + "/footer", Map.of("content", "", "contentDoc", doc));
        var shown = page(browser(), address + "/" + post);
        assertThat(shown).contains("&lt;script&gt;alert(1)", "rel=\"nofollow ugc noopener noreferrer\"", "/moum/images/" + mine)
                .doesNotContain("<script>alert(1)", "javascript:alert", "/moum/images/" + (mine + 1000));
        assertThat(get(browser(), "/moum/images/" + mine).statusCode()).isEqualTo(200);
        open(writer, false);
        assertThat(get(browser(), "/moum/images/" + mine).statusCode()).as("closed").isEqualTo(404);
    }

    @Test
    void aMemberWhoLeftShowsNoCollection() throws Exception {
        var leaver = member("pcs-gone");
        long post = write(leaver, open, "떠난 회원의 글", "본문");
        submitForm(leaver, post(open, post), post(open, post) + "/comments", Map.of("content", "떠난 회원 글의 댓글"));
        put(leaver, open, post);
        open(leaver, true);
        var address = address("pcs-gone");
        assertThat(page(browser(), address)).contains("떠난 회원의 글");
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE username = 'pcs-gone'");
        assertThat(get(browser(), address).statusCode()).isEqualTo(404);
        assertThat(page(browser(), post(open, post))).as("no open collection, so its comments show").contains("떠난 회원 글의 댓글");
    }

    /** The table a member's statistics come from has nothing that could tell who came. */
    @Test
    void visitsKeepOnlyNumbers() {
        assertThat(jdbcTemplate.queryForList("SELECT LOWER(column_name) FROM information_schema.columns "
                + "WHERE LOWER(table_name) = 'post_collection_visit_stats'", String.class))
                .containsExactlyInAnyOrder("id", "collection_id", "stat_date", "kind", "name", "article_id", "visits");
    }
}
