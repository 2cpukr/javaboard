package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollectionFirstPage;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TestHtml.hidden;
import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 사이트 모음: a super administrator makes one and gives it to a member, who (on the site, never in the admin area) picks others' posts, dresses and opens it; it is
 * shown as the site's first page; an author takes their post down and allows it again. Usernames start with "site-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteCollectionTest extends SiteCollectionWebTest {

    private Board everyone;
    private Board membersOnly;
    private Board off;
    private HttpClient admin;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("site-picker", "고른지기", "site-writer", "실린쓴이", "site-other", "다른쓴이", "site-dresser", "꾸밈지기",
                "site-finder", "찾기지기", "site-found", "찾기쓴이", "site-home", "첫화면지기", "site-down", "내린쓴이", "site-downer", "내림지기"));
        var group = openGroup("sitec_group", "사이트 모음 그룹");
        everyone = collected(group, "sitec_all", "사이트 구축기");
        membersOnly = collectedFrom("2", "sitec_members", "사이트 회원 갤러리");
        off = board(group, "sitec_off", "모음 안 되는 곳", true);
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        siteSettings().put(CollectionSwitch.KEY, "true");
        admin = superAdministrator("site-super");
    }

    @Test
    void aMemberIsGivenACollectionAndPicksPostsForEveryone() throws Exception {
        var writer = member("site-writer");
        long first = write(writer, everyone, "실릴 첫 글", "실릴 첫 글의 본문");
        long closed = write(member("site-other"), membersOnly, "실릴 회원 글", "실릴 회원 글의 본문");
        long not = write(writer, off, "못 싣는 글", "본문");

        var found = api(admin, "GET", API + "/managers?q=" + encoded("고른지기"), null).body();
        assertThat(found).contains("\"site-picker\"", "사이트 모음", "관리자 권한은 주지 않습니다", "\"allowed\":true");
        long id = make(admin, "좋은 글", "site-picker");
        assertThat(page(admin, "/admin/site-collections")).contains("좋은 글", "고른지기", "닫힘", "0개");
        assertThat(lastAudit("SITE_COLLECTION_ASSIGN").get("detail").toString()).contains("manager=");
        assertThat(api(admin, "GET", API + "/managers?q=site-picker", null).body()).contains("맡고 있습니다", "\"allowed\":false");
        assertThat(api(admin, "PUT", API + "/" + make(admin, "빈 모음", null) + "/manager", "{\"manager\":\"site-picker\"}").statusCode())
                .as("one collection each").isEqualTo(409);

        var picker = member("site-picker");
        assertThat(page(picker, "/my/profile")).contains("id=\"my-site-collection-link\"");
        assertThat(page(writer, "/my/profile")).doesNotContain("my-site-collection-link");
        assertThat(location(get(picker, "/my/site-collections"))).isEqualTo(desk(picker, id));
        assertThat(page(picker, desk(picker, id))).contains("좋은 글", "아직 실린 글이 없습니다").doesNotContain("실릴 첫 글");
        assertThat(page(picker, desk(picker, id) + "/find")).contains("실릴 첫 글", "실릴 회원 글")
                .doesNotContain("못 싣는 글");
        assertThat(pick(picker, id, everyone, first)).contains("모음에 넣었습니다.", "실린 글 <span>1</span>", "실림");
        pick(picker, id, membersOnly, closed);
        assertThat(pick(picker, id, off, not)).contains("이 게시판의 글은 모음에 넣을 수 없습니다.", "실린 글 <span>2</span>");
        assertThat(press(picker, id, "/posts/" + first + "/move", Map.of("to", "TOP")))
                .satisfies(inOrder("picked-posts", "실릴 첫 글", "실릴 회원 글"));

        var address = siteAddress(id);
        assertThat(get(browser(), address).statusCode()).as("made closed").isEqualTo(404);
        assertThat(page(picker, address)).contains("닫힌 모음입니다", "모음 관리");
        assertThat(page(admin, address)).as("a super administrator has their own screen").doesNotContain("모음 관리");
        openSite(picker, id, true);
        assertThat(page(browser(), address)).contains("<h1>좋은 글</h1>", "고른 사람 고른지기<", "글 2개", "실릴 첫 글의 본문", "<b>실린쓴이</b>",
                        "회원만 볼 수 있는 글이 <b>1개</b>", post(everyone, first), "모음 모두 보기")
                .doesNotContain("실릴 회원 글", "글 모음 보기");
        assertThat(page(writer, address)).contains("실릴 회원 글", "<b>다른쓴이</b>").doesNotContain("회원만 볼 수 있는 글이", "모음 관리");
        assertThat(page(browser(), "/site-collections")).contains("회원들의 글을 주제별로 골라 모았습니다.", "좋은 글", "고른 사람 고른지기")
                .doesNotContain("빈 모음");

        put(writer, everyone, first);
        open(writer, true);
        assertThat(page(browser(), address)).as("the author's own open collection").contains("글 모음 보기", address("site-writer"));
        assertThat(page(browser(), address("site-writer"))).as("a post may be in both").contains("실릴 첫 글");

        assertThat(page(writer, "/notifications")).contains("내 글</span>", "사이트 모음 &quot;좋은 글&quot;에 실렸습니다", "실릴 첫 글");
        press(picker, id, "/posts/" + first + "/delete", Map.of());
        assertThat(page(browser(), address)).doesNotContain("실릴 첫 글");
        pick(picker, id, everyone, first);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'COLLECTION_PICKED' AND target_id = ?",
                Integer.class, first)).as("told once").isEqualTo(1);

        assertThat(page(admin, desk(admin, id))).as("a super administrator changes every one").contains("실린 글 2개", "실릴 첫 글");
        assertThat(api(admin, "PUT", API + "/" + id + "/manager", "{\"manager\":\"\"}").statusCode()).isEqualTo(204);
        assertThat(page(admin, "/admin/site-collections")).contains("담당자 없음");
        assertThat(get(picker, "/my/site-collections").statusCode()).as("nothing to manage any more").isEqualTo(404);
        assertThat(get(picker, desk(picker, id)).statusCode()).isEqualTo(404);
        assertThat(page(browser(), address)).contains("실릴 첫 글").doesNotContain("고른 사람");
    }

    @Test
    void anAuthorTakesTheirPostDownAtOnceAndAllowsItAgain() throws Exception {
        var author = member("site-down");
        long article = write(author, everyone, "내릴 글", "내릴 글의 본문");
        long id = make(admin, "내림 모음", "site-downer");
        long second = make(admin, "둘째 모음", null);
        var manager = member("site-downer");
        pick(manager, id, everyone, article);
        pick(admin, second, everyone, article);
        openSite(manager, id, true);
        assertThat(page(author, post(everyone, article))).contains("사이트 모음 <b>내림 모음</b>에 실려 있습니다.", siteAddress(id), "글 내리기 요청");
        assertThat(page(member("site-other"), post(everyone, article))).doesNotContain("글 내리기 요청");

        takeDown(author, everyone, article);
        assertThat(page(author, post(everyone, article))).contains("요청한 대로 사이트 모음에서 바로 내렸고", "다시 허용", "내릴 글의 본문");
        assertThat(page(browser(), siteAddress(id))).doesNotContain("내릴 글");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_items WHERE article_id = ?", Integer.class, article))
                .as("out of every collection").isZero();
        assertThat(lastAudit("SITE_COLLECTION_TAKEDOWN").get("detail").toString()).endsWith("post=" + article + ", down");

        var asMember = member("site-downer");
        assertThat(page(asMember, "/notifications")).contains("내린쓴이", "님이 글 내리기를 요청해 사이트 모음에서 글이 내려갔습니다.", "내릴 글").doesNotContain("/admin");
        assertThat(location(get(asMember, "/my/site-collections/requests"))).isEqualTo(desk(asMember, id) + "/requests");
        assertThat(get(author, "/my/site-collections/requests").statusCode()).as("not a manager").isEqualTo(404);
        assertThat(page(manager, desk(manager, id))).contains("fresh-requests");
        assertThat(page(manager, desk(manager, id) + "/find")).contains("글쓴이가 내림");
        assertThat(page(manager, desk(manager, id) + "/requests")).contains("글 내리기 요청 <span>1</span>", "내릴 글", "내린쓴이", "새 요청", "내려감").doesNotContain("다시 넣기");
        assertThat(page(manager, desk(manager, id) + "/requests")).as("seen").doesNotContain("새 요청", "fresh-requests");
        assertThat(pick(manager, id, everyone, article)).contains("글쓴이가 내린 글입니다. 글쓴이가 다시 허용하면 넣을 수 있습니다.");

        allowAgain(author, everyone, article);
        assertThat(page(author, post(everyone, article))).contains("다시 허용했습니다.").doesNotContain("다시 허용</button>", "글 내리기 요청</button>");
        assertThat(page(manager, desk(manager, id) + "/requests")).contains("글쓴이가 다시 허용", "다시 넣기");
        var again = submitForm(manager, desk(manager, id) + "/requests", desk(manager, id) + "/posts",
                Map.of("code", everyone.getCode(), "articleId", String.valueOf(article), "fromRequests", "true"));
        assertThat(page(manager, location(again))).contains("모음에 넣었습니다.").doesNotContain("다시 넣기");
        assertThat(page(browser(), siteAddress(id))).contains("내릴 글");
    }

    @Test
    void theManagerFindsPostsByWordsNicknameAndAddress() throws Exception {
        var writer = member("site-found");
        long low = write(writer, everyone, "찾을 라우터 이야기", "본문");
        long high = write(writer, everyone, "찾을 스위치 이야기", "본문");
        long old = write(writer, everyone, "찾을 오래된 이야기", "본문");
        long secret = write(writer, everyone, "찾을 비밀 이야기", "본문");
        jdbcTemplate.update("UPDATE articles SET recommend_count = 5 WHERE id = ?", high);
        jdbcTemplate.update("UPDATE articles SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(200))), old);
        jdbcTemplate.update("UPDATE articles SET is_secret = true WHERE id = ?", secret);
        long id = make(admin, "찾기 모음", "site-finder");
        var finder = member("site-finder");

        assertThat(page(finder, desk(finder, id) + "/find?q=" + encoded("찾을 이야기"))).satisfies(inOrder("찾을 스위치 이야기", "찾을 라우터 이야기"))
                .doesNotContain("찾을 오래된 이야기", "찾을 비밀 이야기");
        assertThat(page(finder, desk(finder, id) + "/find?q=" + encoded("찾기쓴이") + "&period=ALL&order=NEWEST"))
                .contains("찾을 라우터 이야기", "찾을 오래된 이야기").doesNotContain("찾을 비밀 이야기");
        var at = "http://localhost:" + port + post(everyone, old) + "?page=2#comments";
        assertThat(page(finder, desk(finder, id) + "/find?q=" + encoded(at))).contains("찾을 오래된 이야기").doesNotContain("찾을 라우터 이야기");
        assertThat(page(finder, desk(finder, id) + "/find?q=" + encoded(post(everyone, secret)))).contains("찾은 글이 없습니다");
        assertThat(page(finder, desk(finder, id) + "/find?q=" + encoded("찾을") + "&board=" + membersOnly.getCode())).contains("찾은 글이 없습니다");

        var added = submitForm(finder, desk(finder, id) + "/find", desk(finder, id) + "/posts?q=" + encoded("찾을 라우터") + "&order=VIEWED&period=YEAR",
                Map.of("code", everyone.getCode(), "articleId", String.valueOf(low)));
        assertThat(page(finder, added.headers().firstValue("Location").orElseThrow().replaceFirst("^https?://[^/]+", "")))
                .as("back to the same search").contains("value=\"찾을 라우터\"", "모음에 넣었습니다.").doesNotContain("찾을 스위치 이야기");
    }

    @Test
    void theManagerDressesIt() throws Exception {
        long article = write(member("site-other"), everyone, "꾸민 사이트 글", "본문");
        long id = make(admin, "꾸밀 모음", "site-dresser");
        var dresser = member("site-dresser");
        pick(dresser, id, everyone, article);
        openSite(dresser, id, true);
        var address = siteAddress(id);
        var look = desk(dresser, id) + "/look";
        assertThat(page(browser(), address)).contains("pc-tiles").doesNotContain("data-palette");

        var opened = hidden(page(dresser, look), "shown");
        var openedByAdmin = hidden(page(admin, desk(admin, id) + "/look"), "shown");
        dress(dresser, id, Map.of("title", "꾸민 모음", "intro", "한 줄 소개입니다", "style", "MAGAZINE", "theme", "nord"));
        var older = Map.of("title", "옛 탭 제목", "intro", "", "style", "TILES", "theme", "", "shown", opened);
        assertThat(page(dresser, path(submitForm(dresser, look, desk(dresser, id) + "/name", older))))
                .contains("그사이 다른 창에서 제목이나 소개가 바뀌어 저장하지 않았습니다.", "value=\"꾸민 모음\"");
        var olderByAdmin = new HashMap<>(older);
        olderByAdmin.put("shown", openedByAdmin);
        assertThat(page(admin, path(submitForm(admin, desk(admin, id) + "/look", desk(admin, id) + "/dress", olderByAdmin))))
                .contains("그사이 다른 창에서 제목이나 스타일이 바뀌어 저장하지 않았습니다.", "value=\"꾸민 모음\"");
        assertThat(page(browser(), address)).contains("<h1>꾸민 모음</h1>", "한 줄 소개입니다", "pc-magazine", "data-theme=\"nord\"", "id=\"site-columns\"");
        assertThat(page(dresser, desk(dresser, id))).contains("크게 보임");
        assertThat(submitForm(dresser, look, desk(dresser, id) + "/dress", Map.of("title", " ", "intro", "", "style", "LIST", "theme", "")).body())
                .contains("제목을 입력하세요.");
        assertThat(page(browser(), address)).as("refused as a whole").contains("pc-magazine");

        var imported = page(dresser, path(submitForm(dresser, look, desk(dresser, id) + "/theme/code",
                Map.of("code", "--color-base-100: #ffffff; --color-base-content: #222222; --color-primary: #336699;"))));
        var colors = imported.replaceFirst("(?s).*name=\"colors\" value=\"([0-9a-f-]+)\".*", "$1");
        assertThat(page(dresser, address + "?palette=" + colors)).contains("아직 저장하지 않았습니다", "data-palette=\"" + colors + "\"");
        assertThat(page(browser(), address + "?palette=" + colors)).doesNotContain("data-palette");
        submitForm(dresser, look, desk(dresser, id) + "/theme/colors", Map.of("colors", colors));
        dress(dresser, id, Map.of("title", "꾸민 모음", "intro", "", "style", "LIST", "theme", "imported"));
        assertThat(page(browser(), address)).contains("data-palette=\"" + colors + "\"", "pc-list").doesNotContain("한 줄 소개입니다");

        var picture = submitMultipart(dresser, look, desk(dresser, id) + "/pictures/banner", Map.of(),
                List.of(new Part("file", "banner.png", "image/png", png(1200, 300))));
        assertThat(page(dresser, path(picture))).contains("배너를 바꿨습니다.");
        var shown = page(browser(), address);
        assertThat(shown).contains("sc-banner", "og:image");
        var banner = shown.replaceFirst("(?s).*class=\"sc-banner\" src=\"([^\"]+)\".*", "$1");
        assertThat(get(browser(), banner).headers().firstValue("Content-Type")).contains("image/png");
        assertThat(page(dresser, path(submitMultipart(dresser, look, desk(dresser, id) + "/pictures/banner", Map.of(),
                List.of(new Part("file", "banner.png", "image/png", "no picture".getBytes())))))).contains("picture-problem");
        submitForm(dresser, look, desk(dresser, id) + "/footer", Map.of("content", "매주 월요일에 더합니다"));
        assertThat(page(browser(), address)).contains("sc-footer", "매주 월요일에 더합니다");
        assertThat(submitForm(dresser, look, desk(dresser, id) + "/footer", Map.of("content", "가".repeat(1001))).body()).contains("footer-problem", "가가가");

        // One at a time, as the member's page sends them.
        submitForm(dresser, look, desk(dresser, id) + "/name", Map.of("title", "이름만 바꾼 모음", "intro", "소개만",
                "shown", hidden(page(dresser, look), "shown")));
        submitForm(dresser, look, desk(dresser, id) + "/style", Map.of("style", "MAGAZINE"));
        submitForm(dresser, look, desk(dresser, id) + "/theme", Map.of("theme", "imported"));
        assertThat(page(browser(), address)).contains("<h1>이름만 바꾼 모음</h1>", "소개만", "pc-magazine", "data-palette=\"" + colors + "\"");
        submitForm(dresser, look, desk(dresser, id) + "/theme", Map.of("theme", "nord"));
        assertThat(page(browser(), address)).contains("data-theme=\"nord\"").doesNotContain("data-palette");
        assertThat(page(dresser, look)).contains("pc-preview-window", "꾸민 사이트 글");
        assertThat(submitForm(dresser, look, desk(dresser, id) + "/name", Map.of("title", " ", "intro", "")).body()).contains("제목을 입력하세요.");
        openSite(dresser, id, false);
        assertThat(get(browser(), banner).statusCode()).as("closed with its pictures").isEqualTo(404);
        assertThat(get(dresser, banner).statusCode()).isEqualTo(200);
        submitForm(dresser, look, desk(dresser, id) + "/pictures/banner/delete", Map.of());
        assertThat(get(dresser, banner).statusCode()).isEqualTo(404);
    }

    @Test
    void itIsTheFirstPageForWhomTheSettingsSay() throws Exception {
        long article = write(member("site-other"), everyone, "첫 화면의 글", "첫 화면 글의 본문");
        long id = make(admin, "첫 화면 모음", "site-home");
        var manager = member("site-home");
        siteSettings().put(SiteCollectionFirstPage.KEY, String.valueOf(id));
        try {
            assertThat(page(browser(), "/")).as("closed: the newest posts").contains("recent-posts").doesNotContain("첫 화면 글의 본문");
            openSite(manager, id, true);
            assertThat(page(browser(), "/")).as("empty: the newest posts").contains("recent-posts");
            pick(manager, id, everyone, article);
            assertThat(page(browser(), "/")).contains("<h1>첫 화면 모음</h1>", "첫 화면 글의 본문", "href=\"/latest\"",
                    "<link rel=\"canonical\" href=\"http://localhost:" + port + siteAddress(id) + "\"").doesNotContain("recent-posts");
            assertThat(page(browser(), "/latest")).contains("recent-posts", "첫 화면 모음");
            assertThat(page(member("site-other"), "/")).as("visitors only").contains("recent-posts");
            siteSettings().put(SiteCollectionFirstPage.AUDIENCE_KEY, SiteCollectionFirstPage.EVERYONE);
            assertThat(page(member("site-other"), "/")).contains("<h1>첫 화면 모음</h1>");
            assertThat(page(manager, desk(manager, id))).contains("사이트의 첫 화면으로 쓰고 있습니다.");
            var settings = JsonPath.<List<String>>read(getJson(admin, "/api/admin/settings").body(),
                    "$[?(@.settingKey=='home.first_page')].choices[*].label");
            assertThat(settings).contains("최신 글", "첫 화면 모음");
            assertThat(page(admin, "/admin/settings")).containsPattern("(?s)name=\"home.first_page\"[^>]*checked=\"checked\"[^>]*>\\s*<span>첫 화면 모음</span>");
            siteSettings().put(SiteCollectionSwitch.KEY, "false");
            assertThat(page(browser(), "/")).as("off").contains("recent-posts").doesNotContain("sc-tabs");
            assertThat(get(browser(), siteAddress(id)).statusCode()).isEqualTo(404);
            assertThat(get(browser(), "/site-collections").statusCode()).isEqualTo(404);
            siteSettings().put(SiteCollectionSwitch.KEY, "true");
            assertThat(api(admin, "DELETE", API + "/" + id, null).statusCode()).isEqualTo(204);
            assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'home.first_page'", String.class))
                    .isEqualTo(SiteCollectionFirstPage.LATEST);
            assertThat(page(browser(), "/")).contains("recent-posts");
            assertThat(page(browser(), post(everyone, article))).as("the post stays").contains("첫 화면 글의 본문");
        } finally {
            siteSettings().put(SiteCollectionSwitch.KEY, "true");
            siteSettings().put(SiteCollectionFirstPage.KEY, SiteCollectionFirstPage.LATEST);
            siteSettings().put(SiteCollectionFirstPage.AUDIENCE_KEY, SiteCollectionFirstPage.VISITORS);
        }
    }

    private void dress(HttpClient client, long id, Map<String, String> fields) throws Exception {
        assertThat(path(submitForm(client, desk(client, id) + "/look", desk(client, id) + "/dress", fields))).isEqualTo(desk(client, id) + "/look");
    }

    private static String path(java.net.http.HttpResponse<String> sent) {
        return location(sent).replaceFirst("#.*", "");
    }

    private static String encoded(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
