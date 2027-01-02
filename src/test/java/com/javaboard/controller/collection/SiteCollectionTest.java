package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.SiteCollectionSwitch;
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
 * The site's 모음 at /moum/: a super administrator says which members look after it, and they (on the site, never in the admin area) pick
 * others' posts, dress and open it together; an author takes their post down and allows it again. Usernames start with "site-".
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
        var group = openGroup("sitec_group", "모음 그룹");
        everyone = collected(group, "sitec_all", "사이트 구축기");
        membersOnly = collectedFrom("2", "sitec_members", "사이트 회원 갤러리");
        off = board(group, "sitec_off", "모음 안 되는 곳", true);
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        siteSettings().put(CollectionSwitch.KEY, "true");
        admin = superAdministrator("site-super");
    }

    @Test
    void severalManagersLookAfterTheOneTogether() throws Exception {
        var writer = member("site-writer");
        long first = write(writer, everyone, "실릴 첫 글", "실릴 첫 글의 본문");
        long closed = write(member("site-other"), membersOnly, "실릴 회원 글", "실릴 회원 글의 본문");
        long not = write(writer, off, "못 싣는 글", "본문");

        assertThat(page(admin, ADMIN_LIST)).contains("/moum/", "닫힘", "글 0개", "모음 관리자 0명", "아직 모음 관리자가 없습니다");
        assertThat(addManager(admin, "고른지기").statusCode()).as("by nickname").isEqualTo(204);
        assertThat(addManager(admin, "site-home").statusCode()).as("by username").isEqualTo(204);
        assertThat(lastAudit("SITE_COLLECTION_ASSIGN").get("detail").toString()).endsWith("added");
        assertThat(addManager(admin, "고른지기").body()).contains("이미 모음 관리자입니다.", "member");
        assertThat(addManager(admin, "없는 사람").statusCode()).isEqualTo(404);
        assertThat(addManager(admin, " ").statusCode()).isEqualTo(400);
        assertThat(page(admin, ADMIN_LIST)).contains("모음 관리자 2명").satisfies(inOrder("고른지기", "site-picker", "첫화면지기", "site-home"));

        var picker = member("site-picker");
        var second = member("site-home");
        assertThat(page(picker, "/my/profile")).contains("id=\"my-site-collection-link\"");
        assertThat(page(writer, "/my/profile")).doesNotContain("my-site-collection-link");
        assertThat(get(writer, DESK).statusCode()).as("manages nothing").isEqualTo(404);
        assertThat(page(picker, DESK)).contains("아직 실린 글이 없습니다", "고른지기, 첫화면지기", ">닫혀 있음<").doesNotContain("실릴 첫 글");
        assertThat(page(picker, DESK + "/find")).contains("실릴 첫 글", "실릴 회원 글").doesNotContain("못 싣는 글");
        assertThat(pick(picker, everyone, first)).contains("모음에 넣었습니다.", "실린 글 <span>1</span>", "실림");
        pick(second, membersOnly, closed);
        assertThat(pick(picker, off, not)).contains("이 게시판의 글은 모음에 넣을 수 없습니다.", "실린 글 <span>2</span>");
        for (var manager : List.of(picker, second)) {
            assertThat(page(manager, DESK)).as("both see the same")
                    .satisfies(inOrder("실릴 회원 글", "회원만", "첫화면지기 님이 넣음", "실릴 첫 글", "고른지기 님이 넣음"));
        }
        assertThat(press(second, "/posts/" + first + "/move", Map.of("to", "TOP"))).satisfies(inOrder("picked-posts", "실릴 첫 글", "실릴 회원 글"));
        assertThat(submitInPlace(picker, DESK, DESK + "/posts/" + closed + "/move", Map.of("to", "BEFORE", "before", String.valueOf(first))).statusCode())
                .as("dragged").isEqualTo(204);
        assertThat(page(second, DESK)).satisfies(inOrder("picked-posts", "실릴 회원 글", "실릴 첫 글"));

        assertThat(get(browser(), SITE).statusCode()).as("made closed").isEqualTo(404);
        assertThat(page(picker, SITE)).contains("닫힌 모음입니다", "href=\"/my/moum\"");
        openSite(second, true);
        assertThat(page(picker, SITE)).contains("모음 관리자에게만 보이는 줄입니다.", "href=\"/my/moum\"");
        assertThat(page(admin, SITE)).as("nothing of the admin area").doesNotContain("모음 관리", "/admin");
        assertThat(page(browser(), SITE)).contains("<h1>회원들이 남긴 좋은 글</h1>", "실릴 첫 글의 본문", "실린쓴이", post(everyone, first),
                        "회원들의 글을 골라 모았습니다.").doesNotContain("님이 넣음", "pc-owner", "site-columns", "모음 관리");
        assertThat(location(get(browser(), "/moum"))).isEqualTo(SITE);

        assertThat(page(writer, "/notifications")).contains("모음 &quot;회원들이 남긴 좋은 글&quot;에 실렸습니다", "실릴 첫 글");
        press(second, "/posts/" + first + "/delete", Map.of());
        assertThat(page(browser(), SITE)).doesNotContain("실릴 첫 글");
        pick(picker, everyone, first);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'COLLECTION_PICKED' AND target_id = ?",
                Integer.class, first)).as("told once").isEqualTo(1);

        assertThat(page(admin, ADMIN_DESK)).contains("실린 글 2개", "고른지기 님이 넣음");
        assertThat(removeManager(admin, "site-picker").statusCode()).isEqualTo(204);
        assertThat(get(picker, DESK).statusCode()).as("nothing to manage any more").isEqualTo(404);
        assertThat(page(second, DESK)).as("what they put in stays").contains("실릴 첫 글");
        assertThat(page(browser(), SITE)).contains("실릴 첫 글");
        assertThat(page(admin, location(submitForm(admin, ADMIN_LIST, ADMIN_LIST + "/open", Map.of("open", "false"))))).contains("모음을 닫았습니다.", "닫힘");
        assertThat(get(browser(), SITE).statusCode()).isEqualTo(404);
    }

    @Test
    void anAuthorTakesTheirPostDownAtOnceAndAllowsItAgain() throws Exception {
        var author = member("site-down");
        long article = write(author, everyone, "내릴 글", "내릴 글의 본문");
        managers(admin, "site-downer", "site-home");
        var manager = member("site-downer");
        pick(manager, everyone, article);
        openSite(manager, true);
        assertThat(page(author, post(everyone, article))).contains("모음 <b>회원들이 남긴 좋은 글</b>에 실려 있습니다.", SITE, "글 내리기 요청");
        assertThat(page(member("site-other"), post(everyone, article))).doesNotContain("글 내리기 요청");

        takeDown(author, everyone, article);
        assertThat(page(author, post(everyone, article))).contains("요청한 대로 모음에서 바로 내렸고", "다시 허용", "내릴 글의 본문");
        assertThat(page(browser(), SITE)).doesNotContain("내릴 글");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_items WHERE article_id = ?", Integer.class, article))
                .as("out of it").isZero();
        assertThat(lastAudit("SITE_COLLECTION_TAKEDOWN").get("detail").toString()).endsWith("post=" + article + ", down");

        for (var each : List.of(member("site-downer"), member("site-home"))) {
            assertThat(page(each, "/notifications")).as("every manager is told")
                    .contains("내린쓴이", "님이 글 내리기를 요청해 모음에서 글이 내려갔습니다.", "내릴 글").doesNotContain("/admin");
        }
        assertThat(get(author, "/my/moum/requests").statusCode()).as("not a manager").isEqualTo(404);
        assertThat(page(manager, desk(manager))).contains("fresh-requests");
        assertThat(page(manager, desk(manager) + "/find")).contains("글쓴이가 내림");
        assertThat(page(manager, desk(manager) + "/requests")).contains("글 내리기 요청 <span>1</span>", "내릴 글", "내린쓴이", "새 요청", "내려감").doesNotContain("다시 넣기");
        assertThat(page(manager, desk(manager) + "/requests")).as("seen").doesNotContain("새 요청", "fresh-requests");
        assertThat(pick(manager, everyone, article)).contains("글쓴이가 내린 글입니다. 글쓴이가 다시 허용하면 넣을 수 있습니다.");

        allowAgain(author, everyone, article);
        assertThat(page(author, post(everyone, article))).contains("다시 허용했습니다.").doesNotContain("다시 허용</button>", "글 내리기 요청</button>");
        assertThat(page(manager, desk(manager) + "/requests")).contains("글쓴이가 다시 허용", "다시 넣기");
        var again = submitForm(manager, desk(manager) + "/requests", desk(manager) + "/posts",
                Map.of("code", everyone.getCode(), "articleId", String.valueOf(article), "fromRequests", "true"));
        assertThat(page(manager, location(again))).contains("모음에 넣었습니다.").doesNotContain("다시 넣기");
        assertThat(page(browser(), SITE)).contains("내릴 글");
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
        managers(admin, "site-finder");
        var finder = member("site-finder");

        assertThat(page(finder, desk(finder) + "/find?q=" + encoded("찾을 이야기"))).satisfies(inOrder("찾을 스위치 이야기", "찾을 라우터 이야기"))
                .doesNotContain("찾을 오래된 이야기", "찾을 비밀 이야기");
        assertThat(page(finder, desk(finder) + "/find?q=" + encoded("찾기쓴이") + "&period=ALL&order=NEWEST"))
                .contains("찾을 라우터 이야기", "찾을 오래된 이야기").doesNotContain("찾을 비밀 이야기");
        var at = "http://localhost:" + port + post(everyone, old) + "?page=2#comments";
        assertThat(page(finder, desk(finder) + "/find?q=" + encoded(at))).contains("찾을 오래된 이야기").doesNotContain("찾을 라우터 이야기");
        assertThat(page(finder, desk(finder) + "/find?q=" + encoded(post(everyone, secret)))).contains("찾은 글이 없습니다");
        assertThat(page(finder, desk(finder) + "/find?q=" + encoded("찾을") + "&board=" + membersOnly.getCode())).contains("찾은 글이 없습니다");

        var added = submitForm(finder, desk(finder) + "/find", desk(finder) + "/posts?q=" + encoded("찾을 라우터") + "&order=VIEWED&period=YEAR",
                Map.of("code", everyone.getCode(), "articleId", String.valueOf(low)));
        assertThat(page(finder, added.headers().firstValue("Location").orElseThrow().replaceFirst("^https?://[^/]+", "")))
                .as("back to the same search").contains("value=\"찾을 라우터\"", "모음에 넣었습니다.").doesNotContain("찾을 스위치 이야기");
    }

    @Test
    void theManagerDressesIt() throws Exception {
        long article = write(member("site-other"), everyone, "꾸민 사이트 글", "본문");
        managers(admin, "site-dresser");
        var dresser = member("site-dresser");
        pick(dresser, everyone, article);
        openSite(dresser, true);
        var address = SITE;
        var look = desk(dresser) + "/look";
        assertThat(page(browser(), address)).contains("pc-tiles").doesNotContain("data-palette");

        var opened = hidden(page(dresser, look), "shown");
        var openedByAdmin = hidden(page(admin, desk(admin) + "/look"), "shown");
        dress(dresser, Map.of("title", "꾸민 모음", "intro", "한 줄 소개입니다", "style", "MAGAZINE", "theme", "nord"));
        var older = Map.of("title", "옛 탭 제목", "intro", "", "style", "TILES", "theme", "", "shown", opened);
        assertThat(page(dresser, path(submitForm(dresser, look, desk(dresser) + "/name", older))))
                .contains("그사이 다른 사람이나 다른 창에서 제목이나 소개가 바뀌어 저장하지 않았습니다.", "value=\"꾸민 모음\"");
        var olderByAdmin = new HashMap<>(older);
        olderByAdmin.put("shown", openedByAdmin);
        assertThat(page(admin, path(submitForm(admin, desk(admin) + "/look", desk(admin) + "/dress", olderByAdmin))))
                .contains("그사이 다른 사람이나 다른 창에서 제목이나 스타일이 바뀌어 저장하지 않았습니다.", "value=\"꾸민 모음\"");
        assertThat(page(browser(), address)).contains("<h1>꾸민 모음</h1>", "한 줄 소개입니다", "pc-magazine", "data-theme=\"nord\"");
        assertThat(submitForm(dresser, look, desk(dresser) + "/dress", Map.of("title", " ", "intro", "", "style", "LIST", "theme", "")).body())
                .contains("제목을 입력하세요.");
        assertThat(page(browser(), address)).as("refused as a whole").contains("pc-magazine");

        var imported = page(dresser, path(submitForm(dresser, look, desk(dresser) + "/theme/code",
                Map.of("code", "--color-base-100: #ffffff; --color-base-content: #222222; --color-primary: #336699;"))));
        var colors = imported.replaceFirst("(?s).*name=\"colors\" value=\"([0-9a-f-]+)\".*", "$1");
        assertThat(page(dresser, address + "?palette=" + colors)).contains("아직 저장하지 않았습니다", "data-palette=\"" + colors + "\"");
        assertThat(page(browser(), address + "?palette=" + colors)).doesNotContain("data-palette");
        submitForm(dresser, look, desk(dresser) + "/theme/colors", Map.of("colors", colors));
        dress(dresser, Map.of("title", "꾸민 모음", "intro", "", "style", "LIST", "theme", "imported"));
        assertThat(page(browser(), address)).contains("data-palette=\"" + colors + "\"", "pc-list").doesNotContain("한 줄 소개입니다");

        var picture = submitMultipart(dresser, look, desk(dresser) + "/pictures/banner", Map.of(),
                List.of(new Part("file", "banner.png", "image/png", png(1200, 300))));
        assertThat(page(dresser, path(picture))).contains("배너를 바꿨습니다.");
        var shown = page(browser(), address);
        assertThat(shown).contains("pc-banner", "og:image");
        var banner = shown.replaceFirst("(?s).*class=\"pc-banner\" src=\"([^\"]+)\".*", "$1");
        assertThat(get(browser(), banner).headers().firstValue("Content-Type")).contains("image/png");
        assertThat(page(dresser, path(submitMultipart(dresser, look, desk(dresser) + "/pictures/banner", Map.of(),
                List.of(new Part("file", "banner.png", "image/png", "no picture".getBytes())))))).contains("picture-problem");
        var noFooter = hidden(footerForm(page(dresser, look)), "shown");
        submitForm(dresser, look, desk(dresser) + "/footer", Map.of("content", "매주 월요일에 더합니다", "shown", noFooter));
        assertThat(page(browser(), address)).contains("sc-footer", "매주 월요일에 더합니다");
        assertThat(submitForm(dresser, look, desk(dresser) + "/footer", Map.of("content", "옛 탭 꼬리말", "shown", noFooter)).body())
                .as("what another manager wrote meanwhile stays").contains("footer-problem", "옛 탭 꼬리말");
        assertThat(page(browser(), address)).contains("매주 월요일에 더합니다");
        assertThat(submitForm(dresser, look, desk(dresser) + "/footer", Map.of("content", "가".repeat(1001))).body()).contains("footer-problem", "가가가");

        // One at a time, as the member's page sends them.
        submitForm(dresser, look, desk(dresser) + "/name", Map.of("title", "이름만 바꾼 모음", "intro", "소개만",
                "shown", hidden(page(dresser, look), "shown")));
        submitForm(dresser, look, desk(dresser) + "/style", Map.of("style", "MAGAZINE"));
        submitForm(dresser, look, desk(dresser) + "/theme", Map.of("theme", "imported"));
        assertThat(page(browser(), address)).contains("<h1>이름만 바꾼 모음</h1>", "소개만", "pc-magazine", "data-palette=\"" + colors + "\"");
        submitForm(dresser, look, desk(dresser) + "/theme", Map.of("theme", "nord"));
        assertThat(page(browser(), address)).contains("data-theme=\"nord\"").doesNotContain("data-palette");
        assertThat(page(dresser, look)).contains("pc-preview-window", "꾸민 사이트 글");
        assertThat(submitForm(dresser, look, desk(dresser) + "/name", Map.of("title", " ", "intro", "")).body()).contains("제목을 입력하세요.");
        openSite(dresser, false);
        assertThat(get(browser(), banner).statusCode()).as("closed with its pictures").isEqualTo(404);
        assertThat(get(dresser, banner).statusCode()).isEqualTo(200);
        submitForm(dresser, look, desk(dresser) + "/pictures/banner/delete", Map.of());
        assertThat(get(dresser, banner).statusCode()).isEqualTo(404);
    }

    /** Nothing on the site leads to it: whoever has the address opens it. */
    @Test
    void theFirstPageKnowsNothingOfIt() throws Exception {
        var reader = member("site-other");
        long article = write(reader, everyone, "첫 화면의 글", "첫 화면 글의 본문");
        openSite(admin, true);
        pick(admin, everyone, article);
        try {
            for (var client : List.of(browser(), reader)) {
                assertThat(page(client, "/")).contains("recent-posts").doesNotContain("href=\"/moum/\"", "회원들이 남긴 좋은 글", "sc-tabs");
            }
            for (var old : List.of("/site-collections", "/site-collections/moumsitekey0000001")) {
                assertThat(get(browser(), old).statusCode()).as(old).isEqualTo(404);
            }
            assertThat(page(admin, "/admin/settings")).contains("site.collection_enabled").doesNotContain("home.first_page");
            siteSettings().put(SiteCollectionSwitch.KEY, "false");
            assertThat(get(browser(), SITE).statusCode()).as("off").isEqualTo(404);
            assertThat(page(admin, ADMIN_LIST)).contains("모음이 꺼져 있어");
        } finally {
            siteSettings().put(SiteCollectionSwitch.KEY, "true");
        }
    }

    private void dress(HttpClient client, Map<String, String> fields) throws Exception {
        assertThat(path(submitForm(client, desk(client) + "/look", desk(client) + "/dress", fields))).isEqualTo(desk(client) + "/look");
    }

    private static String footerForm(String look) {
        return look.substring(look.indexOf("id=\"footer-form\""));
    }

    private static String path(java.net.http.HttpResponse<String> sent) {
        return location(sent).replaceFirst("#.*", "");
    }

    private static String encoded(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
