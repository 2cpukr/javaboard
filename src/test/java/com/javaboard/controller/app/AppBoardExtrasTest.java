package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the app gets to look like the web's board pages: a gallery's pictures, the board's write template and post
 * notice (with a post and, for the form it is written in, with the board), and the web editor's tools with the document
 * of a post being edited (its author's only). Usernames start with "appx-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppBoardExtrasTest extends BoardWebTest {

    private Board gallery;

    @BeforeAll
    void seed() {
        members(Map.of("appx-writer", "앱갤러리쓴이", "appx-reader", "앱갤러리본이"));
        var group = openGroup("appx_group", "앱 갤러리 그룹");
        var board = new Board(group, "appx_gallery", new BoardSettings("앱 갤러리", null, 10,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(true, 2, 100, "", true, ImagePosition.TOP, 800, false),
                new BoardEditor(ContentFormat.RICH), new NewMark(24), "gallery"));
        board.useWriteTexts("[기종]\n[사진 설명]", null, true, "안내: https://example.com/guide 를 보세요.", null, PostNoticePosition.TOP);
        gallery = boardRepository.save(board);
        grantDefaults("BOARD", gallery.getId());
    }

    private String token(String username) throws Exception {
        return appToken(username, PASSWORD);
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return appCall("GET", "/api/v1/boards/" + gallery.getCode() + path, token, null);
    }

    private static long createdId(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isIn(200, 201);
        return ((Number) JsonPath.read(response.body(), "$.id")).longValue();
    }

    private long photoPost(String token, String title) throws Exception {
        return createdId(appMultipart("POST", "/api/v1/boards/" + gallery.getCode() + "/articles", token, List.of(
                new Part("article", null, "application/json",
                        ("{\"title\":\"" + title + "\",\"content\":\"사진 한 장\"}").getBytes(StandardCharsets.UTF_8)),
                new Part("files", "사진.png", "image/png", png(40, 30)))));
    }

    /** A post of the web editor with a picture in its text; returns {post, image}. */
    private long[] editorPost(String token, String title) throws Exception {
        long image = createdId(appMultipart("POST", "/api/v1/boards/" + gallery.getCode() + "/images", token,
                List.of(new Part("file", "본문.png", "image/png", png(4, 3)))));
        var doc = "{\\\"type\\\":\\\"doc\\\",\\\"content\\\":[{\\\"type\\\":\\\"image\\\",\\\"attrs\\\":{\\\"id\\\":" + image
                + "}},{\\\"type\\\":\\\"paragraph\\\",\\\"content\\\":[{\\\"type\\\":\\\"text\\\",\\\"text\\\":\\\"본문 글자\\\"}]}]}";
        long post = createdId(appCall("POST", "/api/v1/boards/" + gallery.getCode() + "/articles", token,
                "{\"title\":\"" + title + "\",\"content\":\"본문 글자\",\"contentDoc\":\"" + doc + "\"}"));
        return new long[] {post, image};
    }

    @Test
    void aGallerysListHasEachPostsPictureAtItsAppAddress() throws Exception {
        var writer = token("appx-writer");
        long withFile = photoPost(writer, "첨부 사진 글");
        var rich = editorPost(writer, "편집기 사진 글");
        long plain = createdId(appCall("POST", "/api/v1/boards/" + gallery.getCode() + "/articles", writer,
                "{\"title\":\"사진 없는 글\",\"content\":\"글자만 있습니다\"}"));

        var list = get("/articles", token("appx-reader"));
        assertThat(list.statusCode()).as(list.body()).isEqualTo(200);
        Map<String, String> pictures = JsonPath.read(list.body(), "$.pictures");
        assertThat(pictures.get(String.valueOf(rich[0]))).isEqualTo("/api/v1/boards/appx_gallery/images/" + rich[1]);
        assertThat(pictures.get(String.valueOf(withFile))).startsWith("/api/v1/boards/appx_gallery/" + withFile + "/files/")
                .endsWith("/image");
        assertThat(pictures).doesNotContainKey(String.valueOf(plain));
        assertThat(appCall("GET", pictures.get(String.valueOf(withFile)) + "?size=small", token("appx-reader"), null).statusCode())
                .isEqualTo(200);
    }

    @Test
    void aBlockedMembersPictureIsLeftOut() throws Exception {
        long post = photoPost(token("appx-writer"), "차단될 사진 글");
        var reader = token("appx-reader");
        assertThat(appCall("POST", "/api/v1/messages/blocks", reader, "{\"nickname\":\"앱갤러리쓴이\"}").statusCode()).isLessThan(300);
        try {
            Map<String, String> pictures = JsonPath.read(get("/articles", reader).body(), "$.pictures");
            assertThat(pictures).doesNotContainKey(String.valueOf(post));
        } finally {
            String key = JsonPath.read(appCall("GET", "/api/v1/messages/blocks", reader, null).body(), "$[0].key");
            assertThat(appCall("DELETE", "/api/v1/messages/blocks/" + key, reader, null).statusCode()).isLessThan(300);
        }
    }

    @Test
    void aVisitorsListOffersWritingAfterSigningIn() throws Exception {
        assertThat((Boolean) JsonPath.read(get("", null).body(), "$.signInToWrite")).isTrue();
        assertThat((Boolean) JsonPath.read(get("", token("appx-reader")).body(), "$.signInToWrite")).isFalse();
    }

    @Test
    void theBoardSaysHowManyFilesAPostTakes() throws Exception {
        assertThat((Integer) JsonPath.read(get("", null).body(), "$.maxFiles")).isEqualTo(2);
        var plain = boardRepository.save(new Board(gallery.getGroup(), "appx_nofiles", new BoardSettings("앱 첨부 없음", null, 20,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false, BoardAttachments.OFF,
                new BoardEditor(ContentFormat.RICH), new NewMark(24), "basic")));
        grantDefaults("BOARD", plain.getId());
        assertThat((Integer) JsonPath.read(appCall("GET", "/api/v1/boards/appx_nofiles", null, null).body(), "$.maxFiles")).isZero();
    }

    @Test
    void theWriteTemplateAndThePostNoticeComeWithTheBoardAndThePost() throws Exception {
        assertThat((String) JsonPath.read(get("", null).body(), "$.writeTemplate")).isEqualTo("[기종]\n[사진 설명]");
        var writer = token("appx-writer");
        var untouched = appCall("POST", "/api/v1/boards/" + gallery.getCode() + "/articles", writer,
                "{\"title\":\"양식 그대로\",\"content\":\"[기종]\\n[사진 설명]\"}");
        assertThat(untouched.statusCode()).as(untouched.body()).isEqualTo(409);

        var view = get("/articles/" + photoPost(writer, "안내문 보는 글"), writer).body();
        assertThat((Boolean) JsonPath.read(view, "$.postNotice.top")).isTrue();
        assertThat((Boolean) JsonPath.read(view, "$.postNotice.bottom")).isFalse();
        assertThat((String) JsonPath.read(view, "$.postNotice.parts[1].href")).isEqualTo("https://example.com/guide");
        assertThat((Object) JsonPath.read(view, "$.postNotice.html")).as("written as plain text").isNull();
        // The form a post is written in shows the same, so it comes with the board.
        assertThat((Object) JsonPath.read(get("", writer).body(), "$.postNotice")).isEqualTo(JsonPath.read(view, "$.postNotice"));
    }

    /** What a board is called is no secret in the app, but its notice stands beside posts and forms only. */
    @Test
    void theBoardsNoticeGoesToThoseWhoReadOrWriteThere() throws Exception {
        var group = groupRepository.save(new BoardGroup("appx_members", "앱 회원 그룹", 0, true));
        var board = board(group, "appx_members", "앱 회원 게시판", true);
        board.useWriteTexts(null, null, false, "회원끼리 보는 안내",
                "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"회원끼리 보는 안내\",\"marks\":[{\"type\":\"bold\"}]}]}]}",
                PostNoticePosition.BOTTOM);
        boardRepository.save(board);
        for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
            allow("BOARD", board.getId(), permission, AclSubjectType.LEVEL, "2");
        }

        var visitor = appCall("GET", "/api/v1/boards/appx_members", null, null);
        assertThat(visitor.statusCode()).as(visitor.body()).isEqualTo(200);
        assertThat(visitor.body()).contains("\"postNotice\":null").doesNotContain("회원끼리");
        var member = appCall("GET", "/api/v1/boards/appx_members", token("appx-reader"), null).body();
        assertThat((String) JsonPath.read(member, "$.postNotice.parts[0].text")).isEqualTo("회원끼리 보는 안내");
        assertThat((String) JsonPath.read(member, "$.postNotice.html")).contains("<strong>회원끼리 보는 안내</strong>");
    }

    @Test
    void theEditorsDocumentGoesToThePostsAuthorOnly() throws Exception {
        var writer = token("appx-writer");
        var post = editorPost(writer, "고칠 편집기 글");

        assertThat((Boolean) JsonPath.read(get("", writer).body(), "$.editor")).isTrue();
        var fresh = get("/editor", writer);
        assertThat(fresh.statusCode()).as(fresh.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(fresh.body(), "$.enabled")).isTrue();
        assertThat((String) JsonPath.read(fresh.body(), "$.doc")).contains("[기종]");
        assertThat((String) JsonPath.read(fresh.body(), "$.uploadUrl")).isEqualTo("/api/v1/boards/appx_gallery/images");
        List<String> features = JsonPath.read(fresh.body(), "$.features");
        assertThat(features).contains("bold", "image");

        var edit = get("/editor?article=" + post[0], writer);
        assertThat((String) JsonPath.read(edit.body(), "$.doc")).contains("\"image\"", String.valueOf(post[1]), "본문 글자");
        assertThat(get("/editor?article=" + post[0], token("appx-reader")).statusCode()).isEqualTo(403);
        assertThat(get("/editor", null).statusCode()).isEqualTo(401);
        assertThat(get("/editor?article=" + post[0], null).statusCode()).isEqualTo(401);
    }
}
