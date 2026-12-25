package com.javaboard.controller.message;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Photos sent with a message from the form and the app: kept once for several receivers, shown under the text and as a
 * clip in the boxes, within the site's settings. Usernames start with "mp-".
 */
class MessagePhotoTest extends MessagePhotoWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("mp-from", "쪽지사진보낸이", "mp-to", "쪽지사진받은이", "mp-too", "쪽지사진같이"));
    }

    @Test
    void oneSendingToSeveralMembersKeepsEachPhotoOnce() throws Exception {
        var from = member("mp-from");
        sent(from, List.of("쪽지사진받은이", "쪽지사진같이"), "두 분께 사진", photo("앞면.png"), photo("뒷면.png"));
        long first = messageTo("mp-to", "두 분께 사진");
        long second = messageTo("mp-too", "두 분께 사진");
        assertThat(group(first)).isNotNull().isEqualTo(group(second));
        assertThat(photos.findByGroupIdOrderById(group(first))).extracting("originalName").containsExactly("앞면.png", "뒷면.png");

        var to = member("mp-to");
        assertThat(page(to, "/messages/inbox")).contains("사진 있음");
        assertThat(page(to, "/messages/" + first)).contains("앞면.png", "뒷면.png", photoAddress(first) + "?size=small");
        assertThat(page(member("mp-too"), "/messages/" + second)).contains(photoAddress(second));
        for (var size : List.of("", "?size=small")) {
            var image = get(to, photoAddress(first) + size);
            assertThat(image.statusCode()).isEqualTo(200);
            assertThat(image.headers().firstValue("Content-Type").orElseThrow()).startsWith("image/");
            assertThat(image.headers().firstValue("Cache-Control").orElse("")).doesNotContain("public");
        }
        assertThat(get(from, photoAddress(second)).statusCode()).as("the sender").isEqualTo(200);
    }

    @Test
    void aMessageWithoutPhotosHasNoneOfIt() throws Exception {
        sent(member("mp-from"), List.of("쪽지사진받은이"), "글자만");
        long message = messageTo("mp-to", "글자만");
        assertThat(group(message)).isNull();
        assertThat(page(member("mp-to"), "/messages/" + message)).doesNotContain("message-photo-files");
    }

    @Test
    void theFormSaysTheLimitsAndRefusesWhatIsOverThem() throws Exception {
        var from = member("mp-from");
        assertThat(page(from, "/messages/write")).contains("data-max=\"3\"", "data-max-bytes=\"10485760\"", "사진 첨부");

        siteSettings().set("message.photo_max_count", 1);
        var many = send(from, List.of("쪽지사진받은이"), "너무 많은 사진", List.of(photo("1.png"), photo("2.png")));
        assertThat(many.statusCode()).isEqualTo(200);
        assertThat(many.body()).contains("id=\"files-error\"", "사진은 1장까지 붙일 수 있습니다.");

        siteSettings().set("message.photo_max_mb", 1);
        var large = send(from, List.of("쪽지사진받은이"), "너무 큰 사진",
                List.of(new Part("files", "큰.png", "image/png", new byte[1024 * 1024 + 1])));
        assertThat(large.body()).contains("id=\"files-error\"", "1MB");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE title LIKE '너무 %사진'", Long.class)).isZero();
    }

    @Test
    void theSiteFileLimitHoldsForMessagesToo() throws Exception {
        siteSettings().set("attachment.max_file_mb", 2);
        assertThat(page(member("mp-from"), "/messages/write")).contains("data-max-bytes=\"2097152\"");
    }

    @Test
    void switchedOffNoPhotoIsTakenAndSentOnesStillShow() throws Exception {
        var from = member("mp-from");
        sent(from, List.of("쪽지사진받은이"), "끄기 전 사진", photo("전.png"));
        siteSettings().set("message.photo_enabled", false);
        assertThat(page(from, "/messages/write")).doesNotContain("사진 첨부", "message-photos");
        assertThat(send(from, List.of("쪽지사진받은이"), "끈 뒤 사진", List.of(photo("후.png"))).body())
                .contains("쪽지에 사진을 붙일 수 없습니다.");
        long message = messageTo("mp-to", "끄기 전 사진");
        assertThat(page(member("mp-to"), "/messages/" + message)).contains("전.png");
        sent(from, List.of("쪽지사진받은이"), "끈 뒤 글자만");
    }

    @Test
    void theAppSendsAndShowsThem() throws Exception {
        var from = appToken("mp-from", PASSWORD);
        var to = appToken("mp-to", PASSWORD);
        var compose = appCall("GET", "/api/v1/messages/compose", from, null).body();
        assertThat((Integer) JsonPath.read(compose, "$.photoMax")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(compose, "$.photoMaxBytes")).isEqualTo(10 * 1024 * 1024);

        var json = "{\"recipients\":[\"쪽지사진받은이\"],\"title\":\"앱 사진\",\"content\":\"앱에서\"}".getBytes(StandardCharsets.UTF_8);
        var sent = appMultipart("POST", "/api/v1/messages", from,
                List.of(new Part("message", null, "application/json", json), photo("앱.png")));
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);

        long message = messageTo("mp-to", "앱 사진");
        assertThat((List<Boolean>) JsonPath.read(appCall("GET", "/api/v1/messages", to, null).body(),
                "$.rows[?(@.id == " + message + ")].photos")).containsExactly(true);
        var view = appCall("GET", "/api/v1/messages/" + message, to, null).body();
        assertThat((String) JsonPath.read(view, "$.photos[0].name")).isEqualTo("앱.png");
        assertThat((Integer) JsonPath.read(view, "$.photos[0].width")).isEqualTo(900);
        String url = JsonPath.read(view, "$.photos[0].url");
        assertThat(url).isEqualTo("/api/v1" + photoAddress(message));
        assertThat(appCall("GET", url, to, null).statusCode()).isEqualTo(200);
        assertThat(appCall("GET", url, null, null).statusCode()).isEqualTo(401);
    }
}
