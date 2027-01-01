package com.javaboard.controller.board;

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
import com.javaboard.repository.board.ArticleCommentRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A comment's photo opens as it was uploaded, like the pictures of a post: only on a board with "원본 보기 허용", for those
 * who see the comment and may download there. Usernames start with "cpo-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CommentPhotoOriginalTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private ArticleCommentRepository comments;

    private Board offered;
    private Board off;

    @BeforeAll
    void seed() {
        members(Map.of("cpo-writer", "댓글원본쓴이", "cpo-reader", "댓글원본읽은이"));
        var group = openGroup("cpo_group", "댓글 원본 그룹");
        allow("BOARD_GROUP", group.getId(), AclPermission.DOWNLOAD, AclSubjectType.LEVEL, "2");
        offered = board(group, "cpo_offered", true);
        off = board(group, "cpo_off", false);
        // Secret comments are the author's choice here.
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", offered.getId());
    }

    /** A board that takes photos in comments but no attachments, its pictures 200 wide. */
    private Board board(BoardGroup group, String code, boolean originalView) {
        var board = new Board(group, code, new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF,
                false, false, new BoardAttachments(false, 1, 100, "", false, ImagePosition.TOP, 200, originalView),
                new BoardEditor(ContentFormat.TEXT)));
        board.changeCommentMedia(true, false);
        return boardRepository.save(board);
    }

    private static String post(Board board, long article) {
        return "/boards/" + board.getCode() + "/" + article;
    }

    /** Writes a comment with a photo 600 wide on the post, its smaller copies made; its id. */
    private long photoOn(HttpClient client, String post, boolean secret) throws Exception {
        var fields = new LinkedHashMap<>(Map.of("content", "배선 사진입니다"));
        if (secret) {
            fields.put("secret", "true");
        }
        var matcher = COMMENT_ID.matcher(location(submitMultipart(client, post, post + "/comments", fields,
                List.of(new Part("photo", "사진.png", "image/png", png(600, 300))))));
        assertThat(matcher.find()).isTrue();
        makeTheCopiesLeft();
        return Long.parseLong(matcher.group(1));
    }

    private String address(String post, long comment) {
        return post + "/comment-images/" + comments.findById(comment).orElseThrow().getImageId();
    }

    private HttpResponse<byte[]> fetch(HttpClient client, String path) throws Exception {
        return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static int width(HttpResponse<byte[]> picture) throws Exception {
        assertThat(picture.statusCode()).isEqualTo(200);
        return ImageIO.read(new ByteArrayInputStream(picture.body())).getWidth();
    }

    @Test
    void aPhotoOpensAsItWasUploadedForThoseWhoMayDownload() throws Exception {
        var writer = member("cpo-writer");
        var post = post(offered, write(writer, offered, "배선 자랑", "본문"));
        var photo = address(post, photoOn(writer, post, false));

        var reader = member("cpo-reader");
        assertThat(page(reader, post)).containsPattern("<a href=\"" + photo + "/original\"\\s+target=\"_blank\" rel=\"nofollow noopener\" "
                + "title=\"원본 보기\"\\s+class=\"comment-photo[^\"]*\"><picture>.*<img src=\"" + photo + "\\?size=small\"[^>]* data-width=\"600\"");
        var original = fetch(reader, photo + "/original");
        assertThat(width(original)).isEqualTo(600);
        assertThat(original.headers().firstValue(HttpHeaders.CONTENT_DISPOSITION).orElseThrow()).startsWith("inline");
        assertThat(original.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValue("private, no-store");
        assertThat(original.headers().firstValue("X-Robots-Tag")).hasValue("noindex");
        assertThat(original.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(original.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("sandbox");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attachment_downloads WHERE board_id = ?", Integer.class,
                offered.getId())).as("only attachments are recorded").isZero();

        // Visitors read here but may not download: the copy as wide as the board's pictures, as before.
        assertThat(page(browser(), post)).contains("href=\"" + photo + "\"").doesNotContain("/original", "원본 보기");
        assertThat(width(fetch(browser(), photo))).isEqualTo(200);
        assertThat(fetch(browser(), photo + "/original").statusCode()).isEqualTo(403);
        // The app opens photos its own way, with its token.
        var token = appToken("cpo-reader", PASSWORD);
        assertThat(appCall("GET", "/api/v1/boards/cpo_offered", token, null).body()).doesNotContain("originalView");
        assertThat(get(browser(), "/api/v1" + photo + "/original").statusCode()).isNotEqualTo(200);
    }

    @Test
    void aBoardThatDoesNotOfferOriginalsGivesNone() throws Exception {
        var writer = member("cpo-writer");
        var post = post(off, write(writer, off, "원본 없는 글", "본문"));
        var photo = address(post, photoOn(writer, post, false));
        assertThat(page(writer, post)).contains("href=\"" + photo + "\"").doesNotContain("/original", "원본 보기");
        assertThat(width(fetch(writer, photo))).isEqualTo(200);
        assertThat(fetch(writer, photo + "/original").statusCode()).isEqualTo(404);
        var other = post(offered, write(writer, offered, "다른 게시판 글", "본문"));
        assertThat(fetch(writer, photo.replace(post, other) + "/original").statusCode()).as("by another post's address").isEqualTo(404);
    }

    @Test
    void theOriginalIsOnlyForThoseWhoSeeTheCommentAndGoesWithIt() throws Exception {
        var writer = member("cpo-writer");
        var post = post(offered, write(writer, offered, "비밀 댓글 글", "본문"));
        long comment = photoOn(writer, post, true);
        var original = address(post, comment) + "/original";
        assertThat(width(fetch(writer, original))).isEqualTo(600);
        assertThat(fetch(member("cpo-reader"), original).statusCode()).isEqualTo(404);

        submitForm(writer, post, post + "/comments/" + comment + "/delete", Map.of());
        assertThat(fetch(writer, original).statusCode()).isEqualTo(404);
    }
}
