package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.support.FakeFcmServer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * App push: a device registers its token, a new notification goes to the member's devices through Firebase Cloud
 * Messaging (a stand-in here), the member switches it off, and a token Firebase forgot is dropped. Usernames start
 * with "apppush-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppPushTest extends BoardWebTest {

    private static final FakeFcmServer FCM = new FakeFcmServer();

    @DynamicPropertySource
    static void push(DynamicPropertyRegistry registry) {
        registry.add("javaboard.push.fcm.credentials-file", () -> FCM.credentials().toString());
        registry.add("javaboard.push.fcm.api-base", FCM::baseUrl);
    }

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("apppush-writer", "푸시받는이", "apppush-reader", "푸시보내는이"));
        board = board(openGroup("apppush_group", "푸시 그룹"), "apppush_board", "푸시 게시판", true);
    }

    private String token(String username) throws Exception {
        return appToken(username, PASSWORD);
    }

    private long post(String token) throws Exception {
        var created = appCall("POST", "/api/v1/boards/" + board.getCode() + "/articles", token,
                "{\"title\":\"푸시 받을 글\",\"content\":\"내용\"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return ((Number) JsonPath.read(created.body(), "$.id")).longValue();
    }

    private void comment(long id) throws Exception {
        var comment = appCall("POST", "/api/v1/boards/" + board.getCode() + "/articles/" + id + "/comments",
                token("apppush-reader"), "{\"content\":\"푸시될 댓글\"}");
        assertThat(comment.statusCode()).as(comment.body()).isEqualTo(201);
    }

    private void waitForMessages(int count) throws InterruptedException {
        var until = Instant.now().plus(Duration.ofSeconds(10));
        while (FCM.messages.size() < count && Instant.now().isBefore(until)) {
            Thread.sleep(50);
        }
    }

    @Test
    void aNewNotificationIsPushedToTheRegisteredDeviceUntilTheMemberSwitchesItOff() throws Exception {
        var writer = token("apppush-writer");
        var status = appCall("GET", "/api/v1/me/push", writer, null);
        assertThat(status.body()).contains("\"enabled\":true", "\"registered\":false", "\"available\":true");
        assertThat(appCall("PUT", "/api/v1/me/push/token", writer, "{\"token\":\"device-token-1\"}").statusCode())
                .isEqualTo(204);
        assertThat(appCall("GET", "/api/v1/me/push", writer, null).body()).contains("\"registered\":true");
        assertThat(appCall("PUT", "/api/v1/me/push/token", writer, "{\"token\":\"bad token\"}").statusCode()).isEqualTo(400);

        // Nothing waits in the queue for a member without a device.
        var reader = post(token("apppush-reader"));
        assertThat(appCall("POST", "/api/v1/boards/" + board.getCode() + "/articles/" + reader + "/comments", writer,
                "{\"content\":\"기기 없는 회원에게\"}").statusCode()).isEqualTo(201);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs WHERE payload LIKE CONCAT('%:', ?)",
                Integer.class, userId("apppush-reader"))).isZero();

        long id = post(writer);
        int before = FCM.messages.size();
        comment(id);
        waitForMessages(before + 1);
        var message = FCM.messages.getLast();
        assertThat(message.path("token").asString()).isEqualTo("device-token-1");
        assertThat(message.path("notification").path("body").asString()).contains("푸시보내는이", "푸시 받을 글");
        assertThat(message.path("data").path("kind").asString()).isEqualTo("ARTICLE");
        assertThat(message.path("data").path("articleId").asString()).isEqualTo(String.valueOf(id));

        // Off for every device (the web's notification settings show the same choice).
        assertThat(appCall("PUT", "/api/v1/me/push", writer, "{\"enabled\":false}").statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT enabled FROM notification_channel_settings s JOIN users u "
                + "ON u.id = s.user_id WHERE u.username = 'apppush-writer' AND s.channel = 'APP_PUSH'", Boolean.class)).isFalse();
        int quiet = FCM.messages.size();
        comment(id);
        Thread.sleep(500);
        assertThat(FCM.messages).hasSize(quiet);
        assertThat(appCall("PUT", "/api/v1/me/push", writer, "{\"enabled\":true}").statusCode()).isEqualTo(204);

        // One kind off: that kind is not pushed. What cannot be chosen is refused.
        assertThat(appCall("PUT", "/api/v1/me/push/groups/COMMENTS", writer, "{\"enabled\":false}").statusCode()).isEqualTo(204);
        assertThat((List<Boolean>) JsonPath.read(appCall("GET", "/api/v1/me/push/groups", writer, null).body(),
                "$[?(@.id == 'COMMENTS')].on")).containsExactly(false);
        comment(id);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs WHERE payload LIKE CONCAT('%:', ?)",
                Integer.class, userId("apppush-writer"))).isZero();
        assertThat(FCM.messages).hasSize(quiet);
        for (var fixed : List.of("AI_APPS", "POINTS", "COLLECTIONS", "NOTHING")) {
            assertThat(appCall("PUT", "/api/v1/me/push/groups/" + fixed, writer, "{\"enabled\":false}").statusCode()).as(fixed).isEqualTo(400);
        }
        assertThat(appCall("PUT", "/api/v1/me/push/groups/COMMENTS", writer, "{\"enabled\":true}").statusCode()).isEqualTo(204);
        comment(id);
        waitForMessages(quiet + 1);
        assertThat(FCM.messages).hasSize(quiet + 1);

        // Signing out takes the device's token with it.
        assertThat(appCall("POST", "/api/v1/auth/logout", writer, null).statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_sessions WHERE push_token = 'device-token-1'",
                Integer.class)).isZero();
    }

    @Test
    void aTokenFirebaseForgotIsDroppedAndATokenMovesToTheNewSignIn() throws Exception {
        var first = token("apppush-reader");
        appCall("PUT", "/api/v1/me/push/token", first, "{\"token\":\"moving-token\"}");
        var second = token("apppush-reader");
        appCall("PUT", "/api/v1/me/push/token", second, "{\"token\":\"moving-token\"}");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_sessions WHERE push_token = 'moving-token'",
                Integer.class)).as("one sign-in holds a token").isEqualTo(1);

        FCM.gone.add("moving-token");
        var writer = token("apppush-writer");
        // The reader writes a post, the writer comments on it: the reader's (forgotten) device is told.
        var readerPost = appCall("POST", "/api/v1/boards/" + board.getCode() + "/articles", second,
                "{\"title\":\"사라질 토큰 글\",\"content\":\"내용\"}");
        long readerId = ((Number) JsonPath.read(readerPost.body(), "$.id")).longValue();
        appCall("POST", "/api/v1/boards/" + board.getCode() + "/articles/" + readerId + "/comments", writer,
                "{\"content\":\"사라진 기기로 가는 댓글\"}");
        var until = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(until) && jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_sessions WHERE push_token = 'moving-token'", Integer.class) > 0) {
            Thread.sleep(50);
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_sessions WHERE push_token = 'moving-token'",
                Integer.class)).isZero();
    }
}
