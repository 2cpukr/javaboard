package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.message.MessageSettings;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Messages in the app: the web's boxes, rules and blocks over JSON. Usernames start with "appmsg-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppMessageTest extends BoardWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("appmsg-sender", "앱쪽지보낸이", "appmsg-receiver", "앱쪽지받은이", "appmsg-other", "앱쪽지남", "appmsg-level1", "앱쪽지레벨일"));
        jdbcTemplate.update("UPDATE users SET member_level = 1 WHERE username = 'appmsg-level1'");
    }

    @BeforeEach
    void clear() {
        jdbcTemplate.update("DELETE FROM messages WHERE sender_id IN (SELECT id FROM users WHERE username LIKE 'appmsg-%')");
        jdbcTemplate.update("DELETE FROM message_blocks WHERE blocker_id IN (SELECT id FROM users WHERE username LIKE 'appmsg-%')");
    }

    private static String message(String to, String title) {
        return "{\"recipients\":[\"" + to + "\"],\"title\":\"" + title + "\",\"content\":\"앱에서 보낸 내용\"}";
    }

    @Test
    void aMessageSentFromTheAppIsReadAndAnsweredThere() throws Exception {
        var sender = appToken("appmsg-sender", PASSWORD);
        var receiver = appToken("appmsg-receiver", PASSWORD);

        var sent = appCall("POST", "/api/v1/messages", sender, message("앱쪽지받은이", "앱 쪽지"));
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
        assertThat((Integer) JsonPath.read(sent.body(), "$.sent")).isEqualTo(1);

        var inbox = appCall("GET", "/api/v1/messages", receiver, null);
        assertThat(inbox.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(inbox.body(), "$.box")).isEqualTo("inbox");
        assertThat((Integer) JsonPath.read(inbox.body(), "$.unread")).isEqualTo(1);
        assertThat((String) JsonPath.read(inbox.body(), "$.rows[0].counterpart")).isEqualTo("앱쪽지보낸이");
        long id = ((Number) JsonPath.read(inbox.body(), "$.rows[0].id")).longValue();

        // The notification opens as the app's message screen.
        var notifications = appCall("GET", "/api/v1/notifications", receiver, null);
        long notificationId = ((Number) JsonPath.read(notifications.body(), "$.items[0].id")).longValue();
        var destination = appCall("POST", "/api/v1/notifications/" + notificationId + "/open", receiver, null);
        assertThat((String) JsonPath.read(destination.body(), "$.kind")).isEqualTo("MESSAGE");
        assertThat(((Number) JsonPath.read(destination.body(), "$.messageId")).longValue()).isEqualTo(id);

        var view = appCall("GET", "/api/v1/messages/" + id, receiver, null);
        assertThat(view.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(view.body(), "$.content")).isEqualTo("앱에서 보낸 내용");
        assertThat((Boolean) JsonPath.read(view.body(), "$.canAnswer")).isTrue();
        assertThat(appCall("GET", "/api/v1/messages/unread-count", receiver, null).body()).isEqualTo("{\"unread\":0}");

        var compose = appCall("GET", "/api/v1/messages/compose?to=%EC%95%B1%EC%AA%BD%EC%A7%80%EB%B3%B4%EB%82%B8%EC%9D%B4&reply=" + id,
                receiver, null);
        assertThat((String) JsonPath.read(compose.body(), "$.title")).isEqualTo("Re: 앱 쪽지");
        List<String> recipients = JsonPath.read(compose.body(), "$.recipients");
        assertThat(recipients).containsExactly("앱쪽지보낸이");
        assertThat((Integer) JsonPath.read(compose.body(), "$.maxRecipients")).isEqualTo(10);
        assertThat((String) JsonPath.read(compose.body(), "$.notice")).isEqualTo(MessageSettings.DEFAULT_NOTICE);

        assertThat((String) JsonPath.read(compose.body(), "$.quote")).endsWith("앱에서 보낸 내용");
        assertThat(JsonPath.<List<String>>read(compose.body(), "$.recent")).isEmpty();
        assertThat(JsonPath.<List<String>>read(appCall("GET", "/api/v1/messages/compose", receiver, null).body(), "$.recent"))
                .containsExactly("앱쪽지보낸이");
        assertThat((String) JsonPath.read(inbox.body(), "$.notice")).startsWith("쪽지는 ");
        assertThat((Object) JsonPath.read(view.body(), "$.mailingUrl")).isNull();

        // The sender sees it read in the sent box; someone else cannot open it.
        var sentBox = appCall("GET", "/api/v1/messages?box=sent", sender, null);
        assertThat((String) JsonPath.read(sentBox.body(), "$.rows[0].readAt")).isNotNull();
        assertThat(appCall("GET", "/api/v1/messages/" + id, appToken("appmsg-other", PASSWORD), null).statusCode())
                .isEqualTo(403);

        assertThat(appCall("DELETE", "/api/v1/messages/" + id, receiver, null).body()).isEqualTo("{\"count\":1}");
        assertThat(appCall("GET", "/api/v1/messages/" + id, receiver, null).statusCode()).isEqualTo(404);
        assertThat(appCall("POST", "/api/v1/messages/delete", sender, "{\"ids\":[" + id + "]}").body())
                .isEqualTo("{\"count\":1}");
    }

    @Test
    void aReceivedMessageIsReportedOnce() throws Exception {
        var sender = appToken("appmsg-sender", PASSWORD);
        var receiver = appToken("appmsg-receiver", PASSWORD);
        appCall("POST", "/api/v1/messages", sender, message("앱쪽지받은이", "신고할 쪽지"));
        long id = ((Number) JsonPath.read(appCall("GET", "/api/v1/messages", receiver, null).body(), "$.rows[0].id")).longValue();
        long sentId = ((Number) JsonPath.read(appCall("GET", "/api/v1/messages?box=sent", sender, null).body(), "$.rows[0].id")).longValue();
        assertThat((Boolean) JsonPath.read(appCall("GET", "/api/v1/messages/" + id, receiver, null).body(), "$.reportable")).isTrue();
        assertThat((Boolean) JsonPath.read(appCall("GET", "/api/v1/messages/" + sentId, sender, null).body(), "$.reportable")).isFalse();

        var path = "/api/v1/messages/" + id + "/report";
        assertThat(appCall("GET", path, null, null).statusCode()).isEqualTo(401);
        assertThat(appCall("GET", path, appToken("appmsg-other", PASSWORD), null).statusCode()).as("someone else's").isEqualTo(404);
        var info = appCall("GET", path, receiver, null);
        assertThat(info.statusCode()).as(info.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(info.body(), "$.summary")).isEqualTo("신고할 쪽지");
        String reason = JsonPath.read(info.body(), "$.reasons[0]");
        assertThat(appCall("POST", path, receiver, "{\"reason\":\"기타\"}").statusCode()).as("기타 needs a text").isEqualTo(400);
        assertThat(appCall("POST", path, receiver, "{\"reason\":\"" + reason + "\"}").statusCode()).isEqualTo(204);
        assertThat(appCall("POST", path, receiver, "{\"reason\":\"" + reason + "\"}").statusCode()).isEqualTo(409);
        assertThat((Boolean) JsonPath.read(appCall("GET", path, receiver, null).body(), "$.reported")).isTrue();
    }

    @Test
    void aKeptMessageIsListedInTheKeptBox() throws Exception {
        var sender = appToken("appmsg-sender", PASSWORD);
        var receiver = appToken("appmsg-receiver", PASSWORD);
        appCall("POST", "/api/v1/messages", sender, message("앱쪽지받은이", "보관할 쪽지"));
        long id = ((Number) JsonPath.read(appCall("GET", "/api/v1/messages", receiver, null).body(), "$.rows[0].id")).longValue();

        var kept = appCall("POST", "/api/v1/messages/keep", receiver, "{\"ids\":[" + id + "]}");
        assertThat(kept.body()).as(kept.body()).isEqualTo("{\"count\":1}");
        var box = appCall("GET", "/api/v1/messages?box=kept", receiver, null);
        assertThat((String) JsonPath.read(box.body(), "$.box")).isEqualTo("kept");
        assertThat(((Number) JsonPath.read(box.body(), "$.rows[0].id")).longValue()).isEqualTo(id);
        assertThat((Boolean) JsonPath.read(box.body(), "$.rows[0].received")).isTrue();
        assertThat((Boolean) JsonPath.read(appCall("GET", "/api/v1/messages/" + id, receiver, null).body(), "$.kept")).isTrue();
        // Keeping is the member's own: the sender's kept box stays empty, and another member's ids change nothing.
        assertThat((Integer) JsonPath.read(appCall("GET", "/api/v1/messages?box=kept", sender, null).body(), "$.total"))
                .isEqualTo(0);
        assertThat(appCall("POST", "/api/v1/messages/keep", appToken("appmsg-other", PASSWORD), "{\"ids\":[" + id + "]}").body())
                .isEqualTo("{\"count\":0}");

        appCall("POST", "/api/v1/messages/keep", receiver, "{\"ids\":[" + id + "],\"keep\":false}");
        assertThat((Integer) JsonPath.read(appCall("GET", "/api/v1/messages?box=kept", receiver, null).body(), "$.total"))
                .isEqualTo(0);
    }

    @Test
    void theWebRulesRefuseTheSameMessages() throws Exception {
        var sender = appToken("appmsg-sender", PASSWORD);
        var empty = appCall("POST", "/api/v1/messages", sender, "{\"recipients\":[],\"title\":\"제목\",\"content\":\"내용\"}");
        assertThat(empty.statusCode()).isEqualTo(400);
        assertThat(empty.body()).contains("받는 사람을 입력하세요.");
        assertThat(appCall("POST", "/api/v1/messages", sender, message("없는닉네임입니다", "제목")).statusCode()).isEqualTo(400);
        assertThat(appCall("GET", "/api/v1/messages", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void aBlockedMemberCannotBeWrittenTo() throws Exception {
        var receiver = appToken("appmsg-receiver", PASSWORD);
        var blocked = appCall("POST", "/api/v1/messages/blocks", receiver, "{\"nickname\":\"앱쪽지남\"}");
        assertThat(blocked.statusCode()).as(blocked.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(blocked.body(), "$[0].name")).isEqualTo("앱쪽지남");
        String blockedKey = JsonPath.read(blocked.body(), "$[0].key");
        assertThat(blocked.body()).as("members by public id only").doesNotContain("userId");

        var other = appToken("appmsg-other", PASSWORD);
        var check = appCall("GET", "/api/v1/messages/recipients/check?nickname=%EC%95%B1%EC%AA%BD%EC%A7%80%EB%B0%9B%EC%9D%80%EC%9D%B4",
                other, null);
        assertThat((Boolean) JsonPath.read(check.body(), "$.available")).isFalse();
        assertThat(appCall("POST", "/api/v1/messages", other, message("앱쪽지받은이", "막힘")).statusCode()).isEqualTo(400);
        assertThat(appCall("POST", "/api/v1/messages/blocks", receiver, "{\"nickname\":\"앱쪽지받은이\"}").statusCode())
                .isEqualTo(400);

        assertThat(appCall("DELETE", "/api/v1/messages/blocks/" + blockedKey, receiver, null).statusCode()).isEqualTo(204);
        assertThat(appCall("GET", "/api/v1/messages/blocks", receiver, null).body()).isEqualTo("[]");
        assertThat(appCall("POST", "/api/v1/messages", other, message("앱쪽지받은이", "풀림")).statusCode()).isEqualTo(201);
    }

    @Test
    void aLevelOneMemberHasNoMessagesInTheApp() throws Exception {
        var restricted = appToken("appmsg-level1", PASSWORD);
        var inbox = appCall("GET", "/api/v1/messages", restricted, null);
        assertThat(inbox.statusCode()).isEqualTo(403);
        assertThat(inbox.body()).contains("이용이 제한된 회원입니다.");
        assertThat(appCall("POST", "/api/v1/messages", restricted, message("앱쪽지받은이", "막힘")).statusCode()).isEqualTo(403);
        assertThat(appCall("GET", "/api/v1/messages/blocks", restricted, null).statusCode()).isEqualTo(200);

        var sender = appToken("appmsg-sender", PASSWORD);
        assertThat(appCall("POST", "/api/v1/messages", sender, message("앱쪽지레벨일", "받기만")).statusCode()).isEqualTo(201);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = "
                + "(SELECT id FROM users WHERE username = 'appmsg-level1')", Integer.class)).isZero();
    }
}
