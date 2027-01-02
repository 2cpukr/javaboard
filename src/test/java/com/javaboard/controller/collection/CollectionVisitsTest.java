package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.visits.CollectionVisits;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** What a member sees of the visits to their collection. Usernames start with "pcv-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CollectionVisitsTest extends CollectionWebTest {

    private static final String VISITS = MINE + "/visits";
    private static final String GOOGLE = "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)";
    private static final String YETI = "Mozilla/5.0 (compatible; Yeti/1.1; +https://naver.me/spd)";

    @Autowired
    private CollectionVisits visits;

    private Board open;
    private Board members;

    @BeforeAll
    void seed() {
        members(Map.of("pcv-writer", "방문모음이", "pcv-reader", "방문독자", "pcv-none", "방문모음없음", "pcv-range", "방문기간이"));
        open = collected(openGroup("pcv_group", "방문 그룹"), "pcv_open", "방문 게시판");
        members = collectedFrom("2", "pcv_members", "방문 회원 게시판");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    private HttpResponse<String> visit(HttpClient client, String path, String agent, String referer, String etag) throws Exception {
        var request = htmlRequest(path).GET().setHeader(HttpHeaders.USER_AGENT, agent);
        if (referer != null) {
            request.header(HttpHeaders.REFERER, referer);
        }
        if (etag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, etag);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String box(String page, String id) {
        var found = Pattern.compile("id=\"" + id + "\"[^>]*>([\\d,]+)<").matcher(page);
        assertThat(found.find()).as(id).isTrue();
        return found.group(1);
    }

    /** The texts of a section, tags dropped. */
    private static String texts(String page, String section) {
        var start = page.indexOf("id=\"" + section + "\"");
        return page.substring(start, page.indexOf("</section>", start)).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ");
    }

    @Test
    void peopleCountOnceADayAndRobotsApart() throws Exception {
        var writer = member("pcv-writer");
        long rack = write(writer, open, "방문 랙 글", "본문");
        long hidden = write(writer, members, "방문 회원 글", "본문");
        put(writer, open, rack);
        put(writer, members, hidden);
        open(writer, true);
        var address = address("pcv-writer");
        assertThat(page(writer, MINE)).contains("href=\"" + VISITS + "\"");

        page(writer, address);
        page(writer, address + "/" + rack);
        var searched = "https://www.google.com/search?q=secret-words";
        var etag = visit(browser(), address, "Browser A", searched, null).headers().firstValue(HttpHeaders.ETAG).orElseThrow();
        assertThat(visit(browser(), address, "Browser A", null, etag).statusCode()).isEqualTo(304);
        visit(browser(), address + "/" + rack, "Browser A", "http://localhost:" + port + address, null);
        visit(browser(), address + "/" + rack, "Browser A", null, null);
        // Straight to a post, and a page a browser fetched ahead.
        visit(browser(), address + "/" + rack, "Browser B", null, null);
        var ahead = htmlRequest(address).GET().setHeader(HttpHeaders.USER_AGENT, "Browser C").header("Sec-Purpose", "prefetch");
        assertThat(browser().send(ahead.build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(503);
        page(member("pcv-reader"), address + "/" + hidden);
        visit(browser(), address, GOOGLE, null, etag);
        visit(browser(), address + "/" + rack, GOOGLE, null, null);
        visit(browser(), address + "/" + rack, YETI, null, null);
        assertThat(visit(browser(), address + "/" + hidden, YETI, null, null).statusCode()).as("to the sign-in").isEqualTo(302);
        visits.flush();

        var page = page(writer, VISITS);
        assertThat(box(page, "visits-today")).isEqualTo("3");
        assertThat(box(page, "visits-yesterday")).isEqualTo("0");
        assertThat(box(page, "visits-month")).isEqualTo("3");
        assertThat(box(page, "visits-bots")).isEqualTo("3");
        assertThat(texts(page, "posts")).contains("방문 랙 글 구글봇 1, 네이버봇 1 2", "방문 회원 글 회원만 보는 글이라 봇이 못 봅니다 1");
        assertThat(texts(page, "sources")).contains("주소를 바로 엶·알 수 없음 2", "google.com 1");
        assertThat(texts(page, "robots")).contains("구글봇 2 " + visitsToday(), "네이버봇 1 " + visitsToday());
        assertThat(page).doesNotContain("secret-words", "방문독자", "pcv-reader");

        visit(browser(), address, "Browser D", "http://localhost:" + port + "/boards/pcv_open", null);
        visits.flush();
        assertThat(box(page(writer, VISITS), "visits-today")).as("added to the day's row").isEqualTo("4");
    }

    private String visitsToday() {
        return jdbcTemplate.queryForObject("SELECT MAX(stat_date) FROM post_collection_visit_stats", String.class);
    }

    @Test
    void theChartShowsAWeekAMonthOrAYear() throws Exception {
        var writer = member("pcv-range");
        put(writer, open, write(writer, open, "기간 글", "본문"));
        open(writer, true);
        var address = address("pcv-range");
        for (int site = 1; site <= 53; site++) {
            visit(browser(), address, "Browser " + site, "https://site" + site + ".example/", null);
        }
        visits.flush();
        var page = page(writer, VISITS);
        assertThat(page.split("class=\"visit-day\"")).hasSize(31);
        assertThat(page).contains("aria-current=\"true\">30일</a>");
        assertThat(texts(page, "sources")).as("a site's name is taken from the visitor, so only so many are kept")
                .contains("그 밖의 사이트 45곳 48");
        assertThat(page(writer, VISITS + "?range=7").split("class=\"visit-day\"")).hasSize(8);
        assertThat(page(writer, VISITS + "?range=year").split("class=\"visit-day\"")).hasSize(13);
        assertThat(page(writer, VISITS + "?range=%3Cb%3E")).contains("aria-current=\"true\">30일</a>");
    }

    @Test
    void thereIsNothingToSeeWithoutACollection() throws Exception {
        assertThat(get(member("pcv-none"), VISITS).statusCode()).isEqualTo(404);
        assertThat(location(get(browser(), VISITS))).contains("/login");
        siteSettings().put(CollectionSwitch.KEY, "false");
        try {
            assertThat(get(member("pcv-range"), VISITS).statusCode()).isEqualTo(404);
        } finally {
            siteSettings().put(CollectionSwitch.KEY, "true");
        }
    }
}
