package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.GpsPhotos.LATITUDE;
import static com.javaboard.support.GpsPhotos.indexOf;
import static com.javaboard.support.GpsPhotos.jpegWithGps;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The app's posts with photos (the place a photo was taken is removed), reports and notifications. Usernames start
 * with "appc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppContentTest extends BoardWebTest {

    private Board photos;

    @BeforeAll
    void seed() {
        members(Map.of("appc-writer", "앱사진쓴이", "appc-reader", "앱사진읽은이"));
        var group = openGroup("appc_group", "앱 내용 그룹");
        photos = boardRepository.save(new Board(group, "appc_photos", new BoardSettings("appc_photos", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true, false,
                new BoardAttachments(true, 3, 500, "", true, ImagePosition.TOP, 800, false))));
    }

    private String token(String username) throws Exception {
        return appToken(username, PASSWORD);
    }

    /** A post with files as the app sends it: the post as a JSON part {@code article}, the pictures as {@code files}. */
    private HttpResponse<String> postWithPhoto(String token, String json, byte[] photo) throws Exception {
        return appMultipart("POST", "/api/v1/boards/" + photos.getCode() + "/articles", token, List.of(
                new Part("article", null, "application/json", json.getBytes(StandardCharsets.UTF_8)),
                new Part("files", "photo.jpg", "image/jpeg", photo)));
    }

    private long createdId(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return ((Number) JsonPath.read(response.body(), "$.id")).longValue();
    }

    @Test
    void aPhotoPostedFromTheAppIsStoredWithoutWhereItWasTaken() throws Exception {
        var writer = token("appc-writer");
        long id = createdId(postWithPhoto(writer, "{\"title\":\"앱 사진 글\",\"content\":\"사진 한 장\"}", jpegWithGps()));
        var fileId = jdbcTemplate.queryForObject("SELECT id FROM article_attachments WHERE article_id = ?", Long.class, id);

        var path = "/api/v1/boards/" + photos.getCode() + "/" + id + "/files/" + fileId + "/image";
        try (var client = HttpClient.newHttpClient()) {
            var image = client.send(request(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + writer).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertThat(image.statusCode()).isEqualTo(200);
            assertThat(indexOf(image.body(), LATITUDE)).as("no latitude in the stored photo").isEqualTo(-1);
            assertThat(new String(image.body(), StandardCharsets.ISO_8859_1)).doesNotContain("GPSLatitude").contains("Exif");
        }
        var view = appCall("GET", "/api/v1/boards/" + photos.getCode() + "/articles/" + id, writer, null);
        assertThat((String) JsonPath.read(view.body(), "$.attachments.images[0].name")).isEqualTo("photo.jpg");
        assertThat((List<?>) JsonPath.read(view.body(), "$.attachments.files")).as("a photo is not a file to download").isEmpty();
        assertThat((Object) JsonPath.read(view.body(), "$.attachments.images[0].downloadUrl")).isNull();
        assertThat(view.body()).contains(path);

        // Taking it off on edit.
        var edit = appCall("PUT", "/api/v1/boards/" + photos.getCode() + "/articles/" + id, writer,
                "{\"title\":\"앱 사진 글\",\"content\":\"사진을 뗌\",\"removeFiles\":[" + fileId + "]}");
        assertThat(edit.statusCode()).as(edit.body()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_attachments WHERE article_id = ?",
                Integer.class, id)).isZero();
    }

    @Test
    void aPageBeyondEveryListIsAnswered() throws Exception {
        var reader = token("appc-reader");
        for (var list : List.of("/api/v1/boards/" + photos.getCode() + "/articles", "/api/v1/messages", "/api/v1/notifications",
                "/api/v1/me/points", "/api/v1/attendance")) {
            var answer = appCall("GET", list + "?page=" + Integer.MAX_VALUE, reader, null);
            assertThat(answer.statusCode()).as(list + ": " + answer.body()).isEqualTo(200);
        }
        try (var visitor = HttpClient.newHttpClient()) {
            assertThat(get(visitor, "/boards/" + photos.getCode() + "?page=" + Integer.MAX_VALUE).statusCode()).isEqualTo(200);
        }
    }

    @Test
    void aCommentThatWouldCoverThePageIsRefusedWithTheReason() throws Exception {
        var writer = token("appc-writer");
        long id = createdId(appCall("POST", "/api/v1/boards/" + photos.getCode() + "/articles", writer,
                "{\"title\":\"기호 댓글 받을 글\",\"content\":\"내용\"}"));
        var refused = appCall("POST", "/api/v1/boards/" + photos.getCode() + "/articles/" + id + "/comments", writer,
                "{\"content\":\"댓글입니다 a" + "\\u0301".repeat(50) + "\"}");
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
        assertThat(refused.body()).contains("글자 하나에 겹쳐 쓰는 기호는 8개까지 넣을 수 있습니다.");
    }

    @Test
    void theBoardsAttachmentRulesApplyToTheApp() throws Exception {
        var refused = postWithPhoto(token("appc-writer"), "{\"title\":\"글자 파일\",\"content\":\"내용\"}",
                "not a picture".getBytes(StandardCharsets.UTF_8));
        // The same refusal as on the web (409 with the reason).
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(409);
        assertThat(refused.body()).contains("이미지 파일(PNG, JPEG, GIF, WebP)만 첨부할 수 있습니다.");
    }

    @Test
    void aMemberReportsAPostOnceFromTheApp() throws Exception {
        var writer = token("appc-writer");
        long id = createdId(appCall("POST", "/api/v1/boards/" + photos.getCode() + "/articles", writer,
                "{\"title\":\"신고될 앱 글\",\"content\":\"내용\"}"));
        var reader = token("appc-reader");
        var path = "/api/v1/boards/" + photos.getCode() + "/articles/" + id + "/report";

        assertThat(appCall("GET", path, null, null).statusCode()).isEqualTo(401);
        var info = appCall("GET", path, reader, null);
        assertThat(info.statusCode()).as(info.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(info.body(), "$.reported")).isFalse();
        String reason = JsonPath.read(info.body(), "$.reasons[0]");

        assertThat(appCall("POST", path, reader, "{\"reason\":\"기타\"}").statusCode()).as("기타 needs a text").isEqualTo(400);
        assertThat(appCall("POST", path, reader, "{\"reason\":\"" + reason + "\"}").statusCode()).isEqualTo(204);
        assertThat(appCall("POST", path, reader, "{\"reason\":\"" + reason + "\"}").statusCode()).isEqualTo(409);
        assertThat((Boolean) JsonPath.read(appCall("GET", path, reader, null).body(), "$.reported")).isTrue();

        assertThat(appCall("GET", "/api/v1/me/reports", null, null).statusCode()).isEqualTo(401);
        var mine = appCall("GET", "/api/v1/me/reports", reader, null);
        assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(mine.body(), "$.total")).isEqualTo(1);
        assertThat((String) JsonPath.read(mine.body(), "$.rows[0].kind")).isEqualTo("게시글");
        assertThat((String) JsonPath.read(mine.body(), "$.rows[0].reason")).isEqualTo(reason);
        assertThat((Boolean) JsonPath.read(mine.body(), "$.rows[0].open")).isTrue();
        assertThat((String) JsonPath.read(mine.body(), "$.rows[0].target.kind")).isEqualTo("ARTICLE");
        assertThat(((Number) JsonPath.read(mine.body(), "$.rows[0].target.articleId")).longValue()).isEqualTo(id);
        assertThat((Integer) JsonPath.read(appCall("GET", "/api/v1/me/reports", writer, null).body(), "$.total"))
                .as("the reported member sees nothing").isZero();
    }

    @Test
    void aJsonCommentBodyThatCarriesAPhotoFieldIsNotAServerError() throws Exception {
        var writer = token("appc-writer");
        long id = createdId(appCall("POST", "/api/v1/boards/" + photos.getCode() + "/articles", writer,
                "{\"title\":\"사진 칸이 든 JSON 댓글\",\"content\":\"내용\"}"));
        // A photo is only ever a multipart part; a JSON "photo" field (a string, from a tool that is not the app) used
        // to fail to convert into a file and come back as a 500. It is now ignored, so the comment is saved as usual.
        var comment = appCall("POST", "/api/v1/boards/" + photos.getCode() + "/articles/" + id + "/comments", writer,
                "{\"content\":\"사진 칸을 글자로 보냅니다\",\"photo\":\"not a file\"}");
        assertThat(comment.statusCode()).as(comment.body()).isEqualTo(201);
    }

    @Test
    void aCommentNotifiesTheWriterWhoOpensItAsAnAppScreen() throws Exception {
        var writer = token("appc-writer");
        long id = createdId(appCall("POST", "/api/v1/boards/" + photos.getCode() + "/articles", writer,
                "{\"title\":\"알림 받을 앱 글\",\"content\":\"내용\"}"));
        var comment = appCall("POST", "/api/v1/boards/" + photos.getCode() + "/articles/" + id + "/comments",
                token("appc-reader"), "{\"content\":\"앱에서 단 댓글\"}");
        assertThat(comment.statusCode()).as(comment.body()).isEqualTo(201);

        assertThat(appCall("GET", "/api/v1/notifications", null, null).statusCode()).isEqualTo(401);
        var list = appCall("GET", "/api/v1/notifications", writer, null);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(((Number) JsonPath.read(list.body(), "$.unread")).intValue()).isPositive();
        long notification = ((Number) JsonPath.read(list.body(), "$.items[0].id")).longValue();

        var open = appCall("POST", "/api/v1/notifications/" + notification + "/open", writer, null);
        assertThat(open.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(open.body(), "$.kind")).isEqualTo("ARTICLE");
        assertThat((String) JsonPath.read(open.body(), "$.boardCode")).isEqualTo(photos.getCode());
        assertThat(((Number) JsonPath.read(open.body(), "$.articleId")).longValue()).isEqualTo(id);
        assertThat((Object) JsonPath.read(open.body(), "$.commentId")).isNotNull();

        var unreadOnly = appCall("GET", "/api/v1/notifications?filter=unread", writer, null).body();
        assertThat((String) JsonPath.read(unreadOnly, "$.filter")).isEqualTo("unread");
        assertThat((java.util.List<Integer>) JsonPath.read(unreadOnly, "$.items[*].id")).as("the opened one is read")
                .doesNotContain((int) notification);
        assertThat((java.util.List<Boolean>) JsonPath.read(unreadOnly, "$.items[*].read")).doesNotContain(true);
        assertThat((String) JsonPath.read(list.body(), "$.filter")).isEqualTo("all");

        assertThat(appCall("POST", "/api/v1/notifications/read-all", writer, null).statusCode()).isEqualTo(200);
        assertThat(((Number) JsonPath.read(appCall("GET", "/api/v1/notifications/unread-count", writer, null).body(),
                "$.unread")).intValue()).isZero();
        assertThat(appCall("DELETE", "/api/v1/notifications/" + notification, writer, null).statusCode()).isEqualTo(204);
        assertThat(appCall("DELETE", "/api/v1/notifications/" + notification, writer, null).statusCode()).isEqualTo(404);
        assertThat(appCall("POST", "/api/v1/notifications/" + notification + "/open", token("appc-reader"), null)
                .statusCode()).as("never someone else's").isEqualTo(404);
    }
}
