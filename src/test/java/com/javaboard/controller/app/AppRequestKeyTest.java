package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.minigame.snail.SnailSettings;
import com.javaboard.service.point.gift.PointGiftSettings;
import com.javaboard.service.request.RequestKeys;
import com.javaboard.support.InParallel;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The same app request sent again with the same {@code Idempotency-Key} is done once and answered the same
 * ({@link RequestKeys}). Usernames start with "apponce-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppRequestKeyTest extends BoardWebTest {

    @Autowired
    private RequestKeys requestKeys;

    private Board board;
    private String writer;
    private String other;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("apponce-writer", "열쇠쓴이", "apponce-other", "열쇠이웃"));
        board = board(openGroup("apponce_group", "앱 열쇠 그룹"), "apponce_board", "앱 열쇠", true);
        siteSettings().set("point.enabled", "true");
        siteSettings().set("point.login", "0");
        siteSettings().set(SnailSettings.ENABLED_KEY, "true");
        writer = appToken("apponce-writer", PASSWORD);
        other = appToken("apponce-other", PASSWORD);
    }

    @AfterAll
    void off() {
        siteSettings().set(SnailSettings.ENABLED_KEY, "false");
        siteSettings().set("point.enabled", "false");
    }

    private HttpResponse<String> post(String path, String token, String key, String body) throws Exception {
        return send(request(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE).header(RequestKeys.HEADER, key)
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private String articles() {
        return "/api/v1/boards/" + board.getCode() + "/articles";
    }

    private int count(String sql, Object... values) {
        return jdbcTemplate.queryForObject(sql, Integer.class, values);
    }

    private static void assertSame(HttpResponse<String> first, HttpResponse<String> again, int status) {
        assertThat(first.statusCode()).as(first.body()).isEqualTo(status);
        assertThat(again.statusCode()).as(again.body()).isEqualTo(status);
        assertThat(again.body()).isEqualTo(first.body());
    }

    @Test
    void aPostAReplyAndACommentSentAgainAreWrittenOnce() throws Exception {
        var key = key();
        var body = "{\"title\":\"한 번만 쓴 글\",\"content\":\"내용\"}";
        var first = post(articles(), writer, key, body);
        assertSame(first, post(articles(), writer, key, body), 201);
        assertThat(count("SELECT count(*) FROM articles WHERE title = '한 번만 쓴 글'")).isEqualTo(1);
        long id = ((Number) JsonPath.read(first.body(), "$.id")).longValue();

        var replyKey = key();
        var reply = "{\"title\":\"한 번만 쓴 답글\",\"content\":\"내용\"}";
        assertSame(post(articles() + "/" + id + "/replies", other, replyKey, reply),
                post(articles() + "/" + id + "/replies", other, replyKey, reply), 201);
        assertThat(count("SELECT count(*) FROM articles WHERE title = '한 번만 쓴 답글'")).isEqualTo(1);

        var commentKey = key();
        var comment = "{\"content\":\"한 번만 쓴 댓글\"}";
        assertSame(post(articles() + "/" + id + "/comments", other, commentKey, comment),
                post(articles() + "/" + id + "/comments", other, commentKey, comment), 201);
        assertThat(count("SELECT count(*) FROM article_comments WHERE content = '한 번만 쓴 댓글'")).isEqualTo(1);

        assertThat(post(articles(), other, key, body).statusCode()).as("another member's key").isEqualTo(201);
        var reused = post(articles() + "/" + id + "/comments", writer, key, comment);
        assertThat(reused.statusCode()).as("the key of another request").isEqualTo(409);
        assertThat(JsonPath.<String>read(reused.body(), "$.code")).isEqualTo(RequestKeys.REUSED);
        assertThat(post(articles(), writer, "short", body).statusCode()).isEqualTo(400);
    }

    @Test
    void aRefusedRequestMayBeSentAgainWithItsKey() throws Exception {
        var key = key();
        var refused = post("/api/v1/messages", writer, key,
                "{\"recipients\":[\"없는회원님\"],\"title\":\"열쇠 쪽지\",\"content\":\"내용\"}");
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
        var body = "{\"recipients\":[\"열쇠이웃\"],\"title\":\"열쇠 쪽지\",\"content\":\"내용\"}";
        var sent = post("/api/v1/messages", writer, key, body);
        assertThat(sent.body()).isEqualTo("{\"sent\":1}");
        assertSame(sent, post("/api/v1/messages", writer, key, body), 201);
        assertThat(count("SELECT count(*) FROM messages WHERE title = '열쇠 쪽지'")).isEqualTo(1);
    }

    @Test
    void aGameAndAGiftSentAgainTakePointsOnce() throws Exception {
        jdbcTemplate.update("UPDATE users SET points = 100000 WHERE username = 'apponce-writer'");
        var key = key();
        assertSame(post("/api/v1/games/snail", writer, key, "{\"snail\":1,\"bet\":200}"),
                post("/api/v1/games/snail", writer, key, "{\"snail\":1,\"bet\":200}"), 200);
        assertThat(count("SELECT count(*) FROM point_histories WHERE user_id = ? AND entry_type = 'USE' AND ref_action = 'MINIGAME'",
                members().id("apponce-writer"))).isEqualTo(1);

        siteSettings().set(PointGiftSettings.ENABLED_KEY, "true");
        try {
            var giftKey = key();
            var gift = "{\"nickname\":\"열쇠이웃\",\"points\":1000}";
            assertSame(post("/api/v1/me/points/gift", writer, giftKey, gift),
                    post("/api/v1/me/points/gift", writer, giftKey, gift), 201);
            assertThat(count("SELECT count(*) FROM point_histories WHERE user_id = ? AND ref_action = 'GIFT_RECEIVE'",
                    members().id("apponce-other"))).isEqualTo(1);
        } finally {
            siteSettings().set(PointGiftSettings.ENABLED_KEY, "false");
        }
    }

    @Test
    void theSameRequestInParallelIsDoneOnce() throws Exception {
        var key = key();
        var answers = InParallel.run(4, n -> post(articles(), writer, key,
                "{\"title\":\"동시에 온 글\",\"content\":\"내용\"}").body());
        assertThat(Set.copyOf(answers)).as("one post, the same answer for all").hasSize(1);
        assertThat(count("SELECT count(*) FROM articles WHERE title = '동시에 온 글'")).isEqualTo(1);
    }

    @Test
    void keysOlderThanADayAreDeleted() throws Exception {
        var key = key();
        assertThat(post(articles(), writer, key, "{\"title\":\"오래된 열쇠\",\"content\":\"내용\"}").statusCode()).isEqualTo(201);
        requestKeys.purge();
        assertThat(count("SELECT count(*) FROM request_keys WHERE request_key = ?", key)).isEqualTo(1);
        requestKeys.purgeBefore(Instant.now().plus(Duration.ofSeconds(1)));
        assertThat(count("SELECT count(*) FROM request_keys")).isZero();
    }
}
