package com.javaboard.controller.editor;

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
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A picture of the web editor opens as it was uploaded: only on a board with "원본 보기 허용", for those who may read the
 * post and download there, and never before it is in a post. Usernames start with "edo-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EditorOriginalTest extends BoardWebTest {

    private Board offered;
    private Board off;

    @BeforeAll
    void seed() {
        members(Map.of("edo-writer", "원본쓴이", "edo-reader", "원본읽은이"));
        var group = openGroup("edo_group", "원본 그룹");
        allow("BOARD_GROUP", group.getId(), AclPermission.DOWNLOAD, AclSubjectType.LEVEL, "2");
        offered = board(group, "edo_offered", true);
        off = board(group, "edo_off", false);
    }

    /** A board that takes no attachments: the editor's pictures follow the setting all the same. */
    private Board board(BoardGroup group, String code, boolean originalView) {
        return boardRepository.save(new Board(group, code, new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT,
                0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(false, 1, 100, "", false, ImagePosition.TOP, 200, originalView),
                new BoardEditor(ContentFormat.RICH, 100))));
    }

    private static String picture(Board board, long image) {
        return "/boards/" + board.getCode() + "/images/" + image;
    }

    private static String post(Board board, long article) {
        return "/boards/" + board.getCode() + "/" + article;
    }

    private long writeWith(HttpClient client, Board board, String title, long image) throws Exception {
        var path = "/boards/" + board.getCode() + "/write";
        return postId(submitForm(client, path, path, pictureFields(title, image)));
    }

    private HttpResponse<byte[]> fetch(HttpClient client, String path) throws Exception {
        return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static int width(HttpResponse<byte[]> picture) throws Exception {
        assertThat(picture.statusCode()).isEqualTo(200);
        return ImageIO.read(new ByteArrayInputStream(picture.body())).getWidth();
    }

    @Test
    void aPictureOpensAsItWasUploadedForThoseWhoMayDownload() throws Exception {
        var writer = member("edo-writer");
        long image = editorImage(writer, offered, png(600, 300));
        assertThat(fetch(writer, picture(offered, image) + "/original").statusCode()).as("not in a post yet").isEqualTo(404);
        long article = writeWith(writer, offered, "벤치마크 화면", image);

        var reader = member("edo-reader");
        assertThat(page(reader, post(offered, article))).contains("<a href=\"" + picture(offered, image)
                + "/original\" target=\"_blank\" rel=\"nofollow noopener\" title=\"원본 보기\" class=\"rich-original\"><img src=\""
                + picture(offered, image) + "\"");
        assertThat(width(fetch(reader, picture(offered, image)))).as("what the post shows").isEqualTo(200);
        var original = fetch(reader, picture(offered, image) + "/original");
        assertThat(width(original)).isEqualTo(600);
        assertThat(original.headers().firstValue(HttpHeaders.CONTENT_DISPOSITION).orElseThrow()).startsWith("inline");
        assertThat(original.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValue("private, no-store");
        assertThat(original.headers().firstValue("X-Robots-Tag")).hasValue("noindex");
        assertThat(original.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(original.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("sandbox");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attachment_downloads WHERE board_id = ?", Integer.class,
                offered.getId())).as("only attachments are recorded").isZero();

        // Visitors read here but may not download: the picture alone, as before.
        var visitor = browser();
        assertThat(page(visitor, post(offered, article))).contains("<img src=\"" + picture(offered, image) + "\"")
                .doesNotContain("/original");
        assertThat(fetch(visitor, picture(offered, image)).statusCode()).isEqualTo(200);
        assertThat(fetch(visitor, picture(offered, image) + "/original").statusCode()).isEqualTo(403);
        // The app shows pictures its own way, with its token.
        var inApp = appCall("GET", "/api/v1/boards/edo_offered/articles/" + article, appToken("edo-reader", PASSWORD), null);
        assertThat((String) JsonPath.read(inApp.body(), "$.article.contentHtml")).contains("/images/" + image)
                .doesNotContain("/original", "<a ");
    }

    @Test
    void theLinkIsAsWideAsThePictureWasMadeAndStandsWithIt() throws Exception {
        var writer = member("edo-writer");
        long image = editorImage(writer, offered, png(600, 300));
        long article = writeWith(writer, offered, "작게 넣은 사진", image);
        jdbcTemplate.update("UPDATE articles SET content_doc = REPLACE(content_doc, ?, ?) WHERE id = ?",
                "\"id\":" + image, "\"id\":" + image + ",\"size\":40,\"textAlign\":\"center\"", article);
        assertThat(page(writer, post(offered, article))).contains("class=\"rich-original rich-size-40 text-align-center\"><img src=\""
                + picture(offered, image) + "\" class=\"rich-size-40 text-align-center\"");
    }

    @Test
    void aPictureNarrowerThanTheBoardShowsIsTheOriginalAlready() throws Exception {
        var writer = member("edo-writer");
        long image = editorImage(writer, offered, png(120, 60));
        assertThat(page(writer, post(offered, writeWith(writer, offered, "작은 사진", image))))
                .contains("<img src=\"" + picture(offered, image) + "\"").doesNotContain("/original", "rich-original");
    }

    @Test
    void aBoardThatDoesNotOfferOriginalsGivesNone() throws Exception {
        var writer = member("edo-writer");
        long image = editorImage(writer, off, png(600, 300));
        long article = writeWith(writer, off, "원본 없는 글", image);
        assertThat(page(writer, post(off, article))).contains("<img src=\"" + picture(off, image) + "\"")
                .doesNotContain("/original");
        assertThat(fetch(writer, picture(off, image) + "/original").statusCode()).isEqualTo(404);
        assertThat(fetch(writer, picture(offered, image) + "/original").statusCode()).as("by another board's address").isEqualTo(404);
    }

    /** So a picture turned later is as large as the one uploaded; the board's setting is about its readers. */
    @Test
    void theEditorGetsTheMembersOwnPictureWhole() throws Exception {
        var writer = member("edo-writer");
        long image = editorImage(writer, off, png(600, 300));
        assertThat(width(fetch(writer, picture(off, image) + "?size=original"))).as("not in a post yet").isEqualTo(600);
        writeWith(writer, off, "돌릴 사진", image);
        assertThat(width(fetch(writer, picture(off, image) + "?size=original"))).isEqualTo(600);
        for (var client : List.of(member("edo-reader"), browser())) {
            assertThat(width(fetch(client, picture(off, image) + "?size=original"))).as("what the post shows").isEqualTo(200);
        }
    }

    @Test
    void theOriginalOfASecretPostIsForItsReadersOnly() throws Exception {
        var writer = member("edo-writer");
        long image = editorImage(writer, offered, png(600, 300));
        long article = writeWith(writer, offered, "숨길 글", image);
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", article);
        assertThat(width(fetch(writer, picture(offered, image) + "/original"))).isEqualTo(600);
        for (var client : List.of(member("edo-reader"), browser())) {
            assertThat(fetch(client, picture(offered, image)).statusCode()).isIn(403, 404);
            assertThat(fetch(client, picture(offered, image) + "/original").statusCode()).isIn(403, 404);
        }
    }
}
