package com.javaboard.controller.board;

import com.javaboard.controller.site.PrefetchRules;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Posts the browser fetches before the click: site pages name the rules file, a fetched-ahead page changes nothing
 * until it reports that it is shown, and boards that charge for reading hand nothing out. Usernames start with "pre-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostPrefetchTest extends BoardWebTest {

    private static final String PHONE = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/140.0.0.0 Mobile Safari/537.36";

    @Autowired
    private BoardPointSettingsRepository pointSettings;

    private Board open;
    private Board paid;

    @BeforeAll
    void seed() {
        members(Map.of("pre-writer", "미리쓴이", "pre-reader", "미리읽은이"));
        var group = openGroup("pre_group", "미리 받기 그룹");
        open = board(group, "pre_open", "미리 공개", true);
        paid = board(group, "pre_paid", "미리 유료", true);
        var charge = new BoardPointSettings(paid.getId());
        charge.change(true, 0, -5, 0, 0, 0, 0);
        pointSettings.save(charge);
    }

    @AfterEach
    void restoreSettings() {
        siteSettings().restore();
    }

    @Test
    void sitePagesNameTheRulesFileUnlessTheSettingIsOff() throws Exception {
        assertThat(get(browser(), "/boards/pre_open").headers().firstValue("Speculation-Rules"))
                .hasValue("\"/prefetch-rules/pointer.json\"");
        assertThat(send(request("/boards/pre_open").setHeader("User-Agent", PHONE).GET())
                .headers().firstValue("Speculation-Rules")).hasValue("\"/prefetch-rules/touch.json\"");
        siteSettings().set(PrefetchRules.KEY, false);
        assertThat(get(browser(), "/boards/pre_open").headers().firstValue("Speculation-Rules")).isEmpty();
    }

    @Test
    void theRulesFilesAreReadableByAnyoneAndCacheable() throws Exception {
        for (var file : Map.of("/prefetch-rules/pointer.json", "moderate", "/prefetch-rules/touch.json", "conservative").entrySet()) {
            var rules = get(browser(), file.getKey());
            assertThat(rules.statusCode()).isEqualTo(200);
            assertThat(rules.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/speculationrules+json");
            assertThat(rules.headers().firstValue("Cache-Control").orElseThrow()).contains("max-age=86400", "public");
            assertThat(JsonPath.<String>read(rules.body(), "$.prefetch[0].eagerness")).isEqualTo(file.getValue());
            assertThat(JsonPath.<String>read(rules.body(), "$.prefetch[0].where.and[0].href_matches"))
                    .isEqualTo("/boards/:code/:post");
        }
    }

    @Test
    void aPageFetchedAheadCountsItsViewOnlyOnceItIsShown() throws Exception {
        long id = write(member("pre-writer"), open, "미리 받을 글", "본문");
        var path = "/boards/pre_open/" + id;
        var reader = browser();
        var ahead = ahead(reader, path);
        assertThat(ahead.statusCode()).isEqualTo(200);
        assertThat(ahead.body()).contains("data-seen=\"" + path + "/seen\"");
        assertThat(views(id)).isZero();

        assertThat(shown(reader, path).statusCode()).as("no CSRF token: sendBeacon has none").isEqualTo(204);
        shown(reader, path);
        assertThat(views(id)).as("once a day, like opening it").isEqualTo(1);
        assertThat(page(reader, path)).doesNotContain("data-seen");
        assertThat(views(id)).as("the same reader opening it again").isEqualTo(1);

        assertThat(shown(member("pre-writer"), path).statusCode()).isEqualTo(204);
        assertThat(views(id)).as("the author").isEqualTo(1);
        assertThat(shown(member("pre-reader"), path).statusCode()).isEqualTo(204);
        assertThat(views(id)).isEqualTo(2);
    }

    @Test
    void aBoardThatChargesForReadingHandsNothingOutAhead() throws Exception {
        siteSettings().set("point.enabled", true);
        long id = write(member("pre-writer"), paid, "유료 글", "유료 본문");
        var reader = member("pre-reader");
        jdbcTemplate.update("UPDATE users SET points = 7 WHERE username = 'pre-reader'");
        var ahead = ahead(reader, "/boards/pre_paid/" + id);
        assertThat(ahead.statusCode()).isEqualTo(503);
        assertThat(ahead.body()).isEmpty();
        shown(reader, "/boards/pre_paid/" + id);
        assertThat(points("pre-reader")).isEqualTo(7);
        assertThat(views(id)).as("a report cannot count what was not paid for").isZero();

        assertThat(get(reader, "/boards/pre_paid/" + id).statusCode()).isEqualTo(200);
        assertThat(points("pre-reader")).isEqualTo(2);
        assertThat(views(id)).isEqualTo(1);
    }

    @Test
    void whatTheReaderMayNotOpenIsRefusedWithoutAPage() throws Exception {
        var missing = ahead(browser(), "/boards/pre_open/999999999");
        assertThat(missing.statusCode()).as("thrown away by the browser; the click shows the 404 page").isEqualTo(503);
        assertThat(missing.body()).isEmpty();
        assertThat(shown(browser(), "/boards/pre_open/999999999").statusCode()).isEqualTo(404);
        assertThat(get(browser(), "/boards/pre_open/999999999").statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> ahead(HttpClient client, String path) throws Exception {
        return client.send(htmlRequest(path).setHeader("Sec-Purpose", "prefetch").GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> shown(HttpClient client, String path) throws Exception {
        return client.send(request(path + "/seen").POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private int views(long id) {
        return jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, id);
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }
}
