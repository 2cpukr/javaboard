package com.javaboard.controller.linksummary;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.linksummary.LinkOpens;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.service.linksummary.TodayLinkSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/** "오늘의 링크": its page by days with the search, the boxes, what administrators turn off, and how often links were opened. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TodayLinksWebTest extends LinkPostsWebTest {

    private static final String HOME_BOX = "id=\"today-links\"";
    private static final String SIDE_BOX = "id=\"today-links-side\"";
    private static final String PHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148";

    @Autowired
    private LinkOpens opens;

    private Board open;

    @BeforeAll
    void seed() {
        members(Map.of("todaylink-writer", "오늘올림"));
        open = board(openGroup("todaylink_group", "오늘 그룹"), "todaylink_open", "오늘 게시판", true);
    }

    @BeforeEach
    void onlyWhatATestWrites() {
        jdbcTemplate.update("DELETE FROM post_links");
        places(true, true, true);
    }

    @AfterEach
    void leaveItOff() {
        places(true, false, true);
        jdbcTemplate.update("DELETE FROM post_links");
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
    }

    private void places(boolean page, boolean home, boolean sidebar) {
        siteSettings().put(TodayLinkSettings.PAGE_KEY, page);
        siteSettings().set(HomeLayout.ROWS, home ? "recent2\nlinks" : "");
        siteSettings().put(TodayLinkSettings.SIDEBAR_KEY, sidebar);
    }

    private static String link(String page) {
        return "https://news.todaylink.example.com/" + page;
    }

    private String told(String title, String summary, String page) throws Exception {
        tells("오늘신문", title, summary);
        return post(member("todaylink-writer"), open, "글: " + title, link(page));
    }

    private void daysAgo(String page, int days) {
        jdbcTemplate.update("UPDATE post_links SET listed_at = DATEADD('DAY', ?, listed_at) WHERE address = ?", -days, link(page));
    }

    private static String search(String words) {
        return "/links?q=" + URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    @Test
    void aPostedLinkIsListedWithItsSummaryAndItsPost() throws Exception {
        var post = told("서버 <값> 내림", "석 달 만에 4% 내림", "price");
        assertThat(page(browser(), "/links")).satisfies(inOrder("<title>오늘의 링크 | ", "오늘신문", "href=\"" + link("price") + "\"",
                "서버 &lt;값&gt; 내림</a>", "석 달 만에 4% 내림", "href=\"" + post + "\"", "글: 서버 &lt;값&gt; 내림</a>", "오늘 게시판", "오늘올림", ">" + LocalDate.now(ZoneId.of("Asia/Seoul")).toString().substring(5) + " "))
                .doesNotContain("comment-mark").contains("rel=\"canonical\"", "og:title");
        assertThat(page(browser(), "/")).satisfies(inOrder(HOME_BOX, "석 달 만에 4% 내림")).doesNotContain(SIDE_BOX);
        assertThat(page(browser(), "/boards/todaylink_open")).satisfies(inOrder(SIDE_BOX, "서버 &lt;값&gt; 내림</a>", "글: 서버"))
                .doesNotContain(HOME_BOX, "석 달 만에");
        assertThat(page(browser(), "/links")).as("the page needs no box beside it").doesNotContain(SIDE_BOX);
    }

    @Test
    void theSameLinkStandsOnceWithItsFirstPost() throws Exception {
        var first = told("같은 기사", "한 번만", "same");
        var second = post(member("todaylink-writer"), open, "나중 글", link("same?utm_source=x"));
        assertThat(page(browser(), "/links")).contains("href=\"" + first + "\"").doesNotContain("나중 글");
        submitForm(member("todaylink-writer"), first, first + "/delete", Map.of());
        assertThat(page(browser(), "/links")).contains("href=\"" + second + "\"", "나중 글").doesNotContain("글: 같은 기사");
    }

    @Test
    void eachDayHasItsOwnPageLeadingToTheOnesBesideIt() throws Exception {
        told("오늘 기사", "오늘 것", "now");
        told("어제 기사", "어제 것", "yesterday");
        told("옛날 기사", "옛날 것", "long-ago");
        daysAgo("yesterday", 1);
        daysAgo("long-ago", 40);
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        assertThat(page(browser(), "/links")).satisfies(inOrder("오늘 기사", "어제 기사", today.minusDays(1).toString().substring(5) + " ", "옛날 기사", "href=\"/links/" + today + "\">하루씩 보기"));
        var day = "/links/" + today.minusDays(1);
        assertThat(page(browser(), day)).satisfies(inOrder("<title>" + today.minusDays(1).getYear() + "년 ", "일 링크", "어제 기사",
                "href=\"/links/" + today.minusDays(40) + "\" rel=\"prev\"", "href=\"/links/" + today + "\" rel=\"next\""))
                .contains(day + "\">").doesNotContain("오늘 기사", "옛날 기사", "noindex");
        for (var none : List.of("/links/" + today.minusDays(5), "/links/2026-13-40", "/links/nothing")) {
            assertThat(get(browser(), none).statusCode()).as(none).isEqualTo(404);
        }
        assertThat(get(browser(), "/sitemap-boards.xml").body()).contains("/links</loc>", day + "</loc>", "/links/" + today.minusDays(40) + "</loc>")
                .doesNotContain("/links/" + today.minusDays(5));
    }

    /** A box that is turned on is always there: with the newest links however old, and without any it says so. */
    @Test
    void theBoxesStandWithOldLinksAndWithoutAny() throws Exception {
        told("그저께 기사", "그저께 것", "two");
        daysAgo("two", 2);
        assertThat(page(browser(), "/")).satisfies(inOrder(HOME_BOX, "그저께 기사", LocalDate.now(ZoneId.of("Asia/Seoul")).minusDays(2).toString().substring(5) + " "));
        daysAgo("two", 60);
        assertThat(page(browser(), "/")).satisfies(inOrder(HOME_BOX, "그저께 기사"));
        assertThat(page(browser(), "/boards/todaylink_open")).satisfies(inOrder(SIDE_BOX, "그저께 기사"));
        jdbcTemplate.update("DELETE FROM post_links");
        for (var boxed : Map.of("/", HOME_BOX, "/boards/todaylink_open", SIDE_BOX).entrySet()) {
            assertThat(page(browser(), boxed.getKey())).satisfies(inOrder(boxed.getValue(), "아직 모인 링크가 없습니다.")).doesNotContain("today-links-list");
        }
        assertThat(page(browser(), "/links")).contains("아직 모인 링크가 없습니다.");
        assertThat(pageAsVisitor(PHONE, "/")).satisfies(inOrder("id=\"board-strip\"", "href=\"/links\"")).doesNotContain(HOME_BOX, SIDE_BOX);
    }

    @Test
    void aSearchFindsTheTitleTheSummaryAndTheSource() throws Exception {
        told("하드디스크 30TB 나옴", "소음은 비슷함", "disk");
        told("스위치 전력 비교", "팬 없는 제품이 6W", "switch");
        daysAgo("disk", 400);
        assertThat(page(browser(), search("하드디스크"))).contains("하드디스크 30TB", "noindex").doesNotContain("스위치 전력");
        assertThat(page(browser(), search("없는 제품이"))).contains("스위치 전력").doesNotContain("하드디스크 30TB");
        assertThat(page(browser(), search("오늘신문"))).contains("하드디스크 30TB", "스위치 전력");
        assertThat(page(browser(), search("없는낱말"))).contains("검색된 링크가 없습니다.");
        assertThat(page(browser(), search("%신문%"))).as("no wildcards").doesNotContain("하드디스크 30TB");
        assertThat(page(browser(), search("가"))).as("too short: the reason, over all links").satisfies(inOrder("value=\"가\"", "글자", "스위치 전력"));
        assertThat(page(browser(), "/links").split("property=\"og:image\"", -1)).as("one preview picture").hasSize(2);
        assertThat(page(browser(), "/links")).doesNotContain("noindex");
    }

    /** Links without a summary stand there too, as high; "요약 있는 것만" leaves them out and is kept for a member. */
    @Test
    void linksWithoutASummaryStandThereUntilTheCheckIsPressed() throws Exception {
        var writer = member("todaylink-writer");
        told("요약한 기사", "요약 있음", "told");
        tells("오늘신문", "정치 기사", "지울 것");
        post(writer, open, "정치 글", link("politics"));
        jdbcTemplate.update("UPDATE link_summaries SET summary = NULL WHERE title = '정치 기사'");
        tells("오늘신문", "읽기 전", "읽기 전");
        post(writer, open, "아직 안 읽은 글", link("unread"));
        jdbcTemplate.update("DELETE FROM link_summaries WHERE title = '읽기 전'");
        siteSettings().set(HomeLayout.ROWS, "recent2\nlinks");
        for (var path : List.of("/", "/links")) {
            assertThat(page(browser(), path)).as(path).satisfies(inOrder(">" + link("unread") + "</a>", "today-link-summary\"></p>", "아직 안 읽은 글",
                    "정치 기사</a>", "today-link-summary\"></p>", "정치 글", "요약한 기사</a>", "요약 있음")).doesNotContain("data-link=\"\"");
        }
        assertThat(page(browser(), "/links")).satisfies(inOrder("href=\"/links?state=summary\"", "요약 있는 것만"));
        var only = page(browser(), "/links?state=summary");
        assertThat(only).contains("요약한 기사", "aria-current=\"true\"", "noindex").doesNotContain("정치 기사", link("unread"));
        assertThat(page(browser(), search("기사") + "&state=summary")).contains("요약한 기사", "name=\"state\" value=\"summary\"").doesNotContain("정치 기사");
        assertThat(page(browser(), search("정치"))).contains("정치 기사");
        var day = "/links/" + LocalDate.now(ZoneId.of("Asia/Seoul"));
        assertThat(page(browser(), day + "?state=summary")).contains("요약한 기사").doesNotContain("정치 기사");

        assertThat(page(writer, "/links")).contains("정치 기사", "aria-pressed=\"false\"");
        var pressed = submitForm(writer, "/links", "/links/choice", Map.of("told", "true", "q", "기사"));
        assertThat(pressed.headers().firstValue(HttpHeaders.LOCATION).orElse("")).contains("/links?q=");
        assertThat(page(writer, "/links")).contains("aria-pressed=\"true\"").doesNotContain("정치 기사");
        assertThat(page(member("todaylink-writer"), day)).as("on another device too").contains("aria-pressed=\"true\"").doesNotContain("정치 기사");
        assertThat(page(writer, "/")).as("the box has them all").contains("정치 기사");
        submitForm(writer, "/links", "/links/choice", Map.of("told", "false", "day", day.substring(7)));
        assertThat(page(writer, "/links")).contains("정치 기사", "aria-pressed=\"false\"");
    }

    /** A day's page somebody shared opens also for who left the check on, though none of its links has a summary. */
    @Test
    void aDayWithoutSummariesIsStillThere() throws Exception {
        told("요약 없는 날", "지울 것", "bare");
        jdbcTemplate.update("UPDATE link_summaries SET summary = NULL WHERE title = '요약 없는 날'");
        assertThat(page(browser(), "/links/" + LocalDate.now(ZoneId.of("Asia/Seoul")) + "?state=summary")).contains("요약이 있는 링크가 없습니다.");
    }

    @Test
    void moreThanAPageIsTurned() throws Exception {
        var writer = member("todaylink-writer");
        tells("오늘신문", "많은 기사", "많은 것");
        for (int i = 0; i < 7; i++) {
            write(writer, open, "많은 글 " + i, link("many-" + i + "-a") + "\n" + link("many-" + i + "-b") + "\n" + link("many-" + i + "-c"));
        }
        summarised();
        var first = page(browser(), "/links");
        assertThat(first.split("today-link-title", -1)).as("twenty a page").hasSize(21);
        assertThat(first).contains("/links?page=2");
        assertThat(page(browser(), "/links?page=2").split("today-link-title", -1)).hasSize(2);
        assertThat(page(browser(), "/links?page=2").split("property=\"og:image\"", -1)).as("one preview picture").hasSize(2);
        assertThat(page(browser(), "/links?page=2")).contains("noindex");
    }

    @Test
    void anAdministratorTurnsEachPlaceOff() throws Exception {
        told("자리 기사", "자리 것", "place");
        places(true, false, true);
        assertThat(page(browser(), "/")).as("the default home page: the sidebar takes its place").contains(SIDE_BOX).doesNotContain(HOME_BOX);
        siteSettings().set(HomeLayout.ROWS, "recent2");
        assertThat(page(browser(), "/")).as("not placed").contains(SIDE_BOX).doesNotContain(HOME_BOX);
        siteSettings().set(HomeLayout.ROWS, "links\nrecent2");
        assertThat(page(browser(), "/")).as("where it is placed").satisfies(inOrder(HOME_BOX, "id=\"recent-posts\"")).doesNotContain(SIDE_BOX);
        places(true, true, false);
        assertThat(page(browser(), "/")).contains(HOME_BOX);
        assertThat(page(browser(), "/boards/todaylink_open")).doesNotContain(SIDE_BOX);
        places(false, true, true);
        assertThat(get(browser(), "/links").statusCode()).isEqualTo(404);
        assertThat(page(browser(), "/")).contains(HOME_BOX).doesNotContain("href=\"/links\"");
        assertThat(get(browser(), "/sitemap-boards.xml").body()).doesNotContain("/links<", "/links/");
        places(true, true, true);
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        assertThat(get(browser(), "/links").statusCode()).isEqualTo(404);
        assertThat(page(browser(), "/")).doesNotContain(HOME_BOX, SIDE_BOX, "link-opens");
    }

    @Test
    void aPhoneHasItInTheRowOfBoards() throws Exception {
        told("휴대폰 기사", "휴대폰 것", "phone");
        assertThat(pageAsVisitor(PHONE, "/")).satisfies(inOrder("id=\"board-strip\"", "최근</a>", "href=\"/links\"", "링크</a>"))
                .doesNotContain(HOME_BOX, SIDE_BOX);
        places(false, true, true);
        assertThat(pageAsVisitor(PHONE, "/")).doesNotContain("href=\"/links\"");
    }

    private HttpResponse<String> opened(HttpClient client, Object link) throws Exception {
        return client.send(request("/go/link?i=" + link).POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Opens from a post and from the page are one number, and nothing is kept of who opened it. */
    @Test
    void openingIsCountedOnceADayForEachBrowser() throws Exception {
        var post = told("센 기사", "센 것", "count");
        var id = jdbcTemplate.queryForObject("SELECT s.id FROM link_summaries s JOIN post_links p ON p.address_key = s.address_key", Long.class);
        assertThat(page(browser(), post)).as("no number in a post").contains("data-link=\"" + id + "\"", "/site-ui/link-opens");
        var reader = browser();
        assertThat(opened(reader, id).statusCode()).as("given a mark first").isEqualTo(202);
        for (int again = 0; again < 3; again++) {
            assertThat(opened(reader, id).statusCode()).isEqualTo(204);
        }
        var other = browser();
        opened(other, id);
        opened(other, id);
        opened(other, 999_999_999L);
        assertThat(opened(other, "abc").statusCode()).isEqualTo(400);
        opens.flush();
        assertThat(page(browser(), "/links")).satisfies(inOrder("센 기사</a>", "2번 열어 봄"));
        assertThat(page(browser(), "/")).as("not in the box").contains(HOME_BOX).doesNotContain("번 열어 봄");
        assertThat(page(browser(), post)).doesNotContain("번 열어 봄");
        // Summarised anew, the count stays.
        assertThat(jdbcTemplate.queryForObject("SELECT opens FROM link_summaries WHERE id = ?", Long.class, id)).isEqualTo(2);
    }

    @Test
    void aRobotIsNotCounted() throws Exception {
        assertThat(send(request("/go/link?i=1").setHeader(HttpHeaders.USER_AGENT, "Mozilla/5.0 (compatible; Googlebot/2.1)")
                .POST(HttpRequest.BodyPublishers.noBody())).headers().allValues(HttpHeaders.SET_COOKIE)).noneMatch(cookie -> cookie.startsWith("daily_mark="));
    }
}
