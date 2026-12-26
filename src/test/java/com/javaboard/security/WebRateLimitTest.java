package com.javaboard.security;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The site's request limits (settings group "스로틀링", {@code web.*}): pages and writes counted per member, or per
 * address when not signed in, 429 with when to try again, and a block for the minutes set; files and the admin area
 * are not counted. Usernames start with "weblimit-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WebRateLimitTest extends BoardWebTest {

    private static final String BOARD = "/boards/weblimit_board";

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("weblimit-reader", "웹한도읽은이", "weblimit-writer", "웹한도쓴이", "weblimit-other", "웹한도다른",
                "weblimit-pictures", "웹한도사진"));
        board = board(openGroup("weblimit_group", "웹 한도 그룹"), "weblimit_board", "웹 한도 게시판", true);
    }

    @AfterEach
    void noLimits() {
        setting("web.rate_limits", "");
        setting("web.write_rate_limits", "");
        setting("web.not_found_limits", "");
        setting("web.rate_block_minutes", "5");
    }

    private void setting(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    private static long retryAfter(HttpResponse<String> refused) {
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(429);
        return Long.parseLong(refused.headers().firstValue("Retry-After").orElseThrow());
    }

    @Test
    void theSettingsAreInTheRequestLimitGroup() {
        var group = jdbcTemplate.queryForList("SELECT s.setting_key FROM site_settings s JOIN site_setting_groups g "
                + "ON s.group_id = g.id WHERE g.name = '스로틀링' AND s.setting_key LIKE 'web.%'", String.class);
        assertThat(group).containsExactlyInAnyOrder("web.rate_limits", "web.write_rate_limits", "web.not_found_limits",
                "web.rate_block_minutes");
    }

    @Test
    void filesPopupReportsAndTheAdminAreaAreNotCounted() {
        assertThat(WebRateLimit.counts("GET", "/boards/free")).isTrue();
        assertThat(WebRateLimit.counts("GET", "/search")).isTrue();
        assertThat(WebRateLimit.counts("POST", "/boards/free/write")).isTrue();
        assertThat(WebRateLimit.counts("GET", "/api/notifications/unread")).isTrue();
        assertThat(WebRateLimit.counts("GET", "/boards/free/12/files/3")).as("a download").isTrue();
        for (var file : new String[]{"/site-ui/site.css", "/site-images/a.png", "/level-icons/1.png", "/site-icons/i.png",
                "/boards/free/images/7", "/boards/free/12/files/3/image", "/favicon.ico"}) {
            assertThat(WebRateLimit.counts("GET", file)).as(file).isFalse();
        }
        assertThat(WebRateLimit.counts("POST", "/popups/3/seen")).isFalse();
        assertThat(WebRateLimit.counts("POST", "/go/seen")).isFalse();
        assertThat(WebRateLimit.counts("POST", "/boards/free/12/seen")).isFalse();
        assertThat(WebRateLimit.counts("GET", "/go/12")).isTrue();
        assertThat(WebRateLimit.counts("GET", "/admin/boards")).isFalse();
        assertThat(WebRateLimit.counts("PUT", "/api/admin/settings/1")).isFalse();
    }

    /** A script asking for one new mark after another, to be counted as many browsers, is held like one reading too fast. */
    @Test
    void askingForTheDaysMarkIsCountedAndReportingWithItIsNot() throws Exception {
        setting("web.rate_limits", "1분 3");
        setting("web.write_rate_limits", "1분 1");
        setting("web.rate_block_minutes", "0");
        var browser = browser();
        assertThat(reported(browser)).as("given a mark").isEqualTo(202);
        for (int i = 0; i < 5; i++) {
            assertThat(reported(browser)).isEqualTo(204);
        }
        assertThat(reported(browser())).as("no writing: counted like a page").isEqualTo(202);
        assertThat(reported(browser())).isEqualTo(202);
        assertThat(reported(browser())).isEqualTo(429);
        assertThat(reported(browser)).as("who has a mark goes on").isEqualTo(204);
        jdbcTemplate.update("DELETE FROM rate_limit_logs WHERE area = 'WEB' AND user_id IS NULL");
    }

    private int reported(HttpClient browser) throws Exception {
        return browser.send(request("/go/seen?i=1").setHeader("User-Agent", "Mozilla/5.0")
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void aVisitorReadingTooFastGetsAShortPageWhileFilesStillLoad() throws Exception {
        setting("web.rate_limits", "1분 2");
        setting("web.rate_block_minutes", "0");
        assertThat(send(htmlRequest(BOARD)).statusCode()).isEqualTo(200);
        assertThat(send(htmlRequest(BOARD)).statusCode()).isEqualTo(200);
        var refused = send(htmlRequest(BOARD));
        assertThat(retryAfter(refused)).isBetween(1L, 60L);
        assertThat(refused.body()).contains("요청이 너무 많았습니다.").doesNotContain("href=", "src=");
        // The page carries its own style, the only thing its policy allows.
        var style = refused.body().substring(refused.body().indexOf("<style>") + 7, refused.body().indexOf("</style>"));
        var hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(style.getBytes(StandardCharsets.UTF_8)));
        assertThat(refused.headers().allValues("Content-Security-Policy")).singleElement().asString()
                .startsWith("default-src 'none'; style-src 'sha256-" + hash + "'");
        assertThat(refused.headers().firstValue("Content-Type").orElse("")).startsWith("text/html");
        // Going over is kept once in the throttling records, not for every request refused after.
        assertThat(retryAfter(send(htmlRequest(BOARD)))).isBetween(1L, 60L);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rate_limit_logs WHERE area = 'WEB' AND user_id IS NULL",
                Integer.class)).isEqualTo(1);
        // A request that is not a page gets the problem body.
        var json = send(request(BOARD));
        assertThat(retryAfter(json)).isBetween(1L, 60L);
        assertThat((String) JsonPath.read(json.body(), "$.detail")).isEqualTo("요청이 너무 많습니다. 잠시 후 다시 시도하세요.");
        assertThat(send(htmlRequest("/site-ui/site.css")).statusCode()).as("files are not counted").isEqualTo(200);
    }

    @Test
    void anAddressAskingForManyPagesThatDoNotExistIsRefused() throws Exception {
        setting("web.not_found_limits", "1분 2");
        setting("web.rate_block_minutes", "0");
        try (var member = member("weblimit-reader")) {
            // Pages that exist are not counted, and a missing file (a deleted picture) is not either.
            assertThat(send(htmlRequest(BOARD)).statusCode()).isEqualTo(200);
            assertThat(send(htmlRequest("/site-ui/missing.css")).statusCode()).isEqualTo(404);
            assertThat(send(htmlRequest("/wp-admin/setup.php")).statusCode()).isEqualTo(404);
            assertThat(send(htmlRequest("/boards/weblimit_nowhere")).statusCode()).isEqualTo(404);
            assertThat(send(htmlRequest(BOARD)).statusCode()).as("at the limit, not over it").isEqualTo(200);
            // The third one is still answered 404; what comes after it is refused, pages that exist too.
            assertThat(send(htmlRequest("/.env")).statusCode()).isEqualTo(404);
            assertThat(retryAfter(send(htmlRequest(BOARD)))).isBetween(1L, 60L);
            assertThat(retryAfter(send(htmlRequest("/phpmyadmin")))).isBetween(1L, 60L);
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rate_limit_logs WHERE area = 'WEB_NOT_FOUND'",
                    Integer.class)).isEqualTo(1);
            assertThat(get(member, BOARD).statusCode()).as("a signed-in member is counted by account").isEqualTo(200);
        }
    }

    @Test
    void membersAreCountedByAccountAndWritesHaveTheirOwnLimit() throws Exception {
        try (var writer = member("weblimit-writer"); var other = member("weblimit-other")) {
            setting("web.write_rate_limits", "1분 2");
            setting("web.rate_block_minutes", "0");
            write(writer, board, "하나", "내용");
            write(writer, board, "둘", "내용");
            var refused = submitForm(writer, BOARD + "/write", BOARD + "/write", fields("셋", "내용", false));
            assertThat(retryAfter(refused)).isBetween(1L, 60L);
            assertThat(get(writer, BOARD).statusCode()).as("reading goes on").isEqualTo(200);
            write(other, board, "다른 회원", "내용");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rate_limit_logs WHERE area = 'WEB' AND user_id = ?",
                    Integer.class, Long.valueOf(userId("weblimit-writer")))).isEqualTo(1);
        }
    }

    /** A review of thirty pictures is not a script; how many a member sends has its own limit ({@code UploadQuota}). */
    @Test
    void theWebEditorsPicturesAreNoWrites() throws Exception {
        assertThat(WebRateLimit.writes("POST", "/boards/free/write")).isTrue();
        assertThat(WebRateLimit.writes("POST", "/boards/free/12/comments")).isTrue();
        assertThat(WebRateLimit.writes("GET", "/boards/free")).isFalse();
        assertThat(WebRateLimit.writes("POST", "/boards/free/images")).isFalse();
        assertThat(WebRateLimit.counts("POST", "/boards/free/images")).as("still one of all requests").isTrue();

        var rich = boardRepository.save(new Board(board.getGroup(), "weblimit_rich", new BoardSettings("웹 한도 사진", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false, BoardAttachments.OFF,
                new BoardEditor(ContentFormat.RICH, 100))));
        try (var writer = member("weblimit-pictures")) {
            setting("web.write_rate_limits", "1분 1");
            setting("web.rate_block_minutes", "0");
            for (int i = 0; i < 3; i++) {
                editorImage(writer, rich, png(4, 3));
            }
            write(writer, rich, "사진 셋", "내용");
            var path = "/boards/weblimit_rich/write";
            assertThat(retryAfter(submitForm(writer, path, path, fields("하나 더", "내용", false)))).isBetween(1L, 60L);
        }
    }

    @Test
    void goingOverBlocksThatMemberForTheMinutesSet() throws Exception {
        try (var reader = member("weblimit-reader"); var other = member("weblimit-other")) {
            setting("web.rate_limits", "1분 3");
            setting("web.rate_block_minutes", "2");
            for (int i = 0; i < 3; i++) {
                assertThat(get(reader, BOARD).statusCode()).isEqualTo(200);
            }
            assertThat(retryAfter(get(reader, BOARD))).isEqualTo(120);
            setting("web.rate_limits", "");
            assertThat(retryAfter(get(reader, "/"))).as("still blocked").isBetween(115L, 120L);
            assertThat(get(other, BOARD).statusCode()).as("counted per member").isEqualTo(200);
        }
    }
}
