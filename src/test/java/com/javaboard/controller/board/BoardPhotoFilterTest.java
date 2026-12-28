package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardCategoryRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "사진 글만" of a board's list: off unless the board turns it on; posts with an image attachment or a web editor image,
 * kept up when a post is edited or copied, together with a category and a search, without others' secret posts, on the
 * web and in the app. Usernames start with "photo-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardPhotoFilterTest extends BoardWebTest {

    @Autowired
    private ArticleSummaryRepository summaries;

    @Autowired
    private BoardCategoryRepository categories;

    private BoardGroup group;

    @BeforeAll
    void seed() {
        members(Map.of("photo-writer", "거르기쓴이", "photo-other", "사진다른이", "photo-manager", "거르기지기"));
        group = openGroup("photo_group", "사진 그룹");
    }

    private Board board(String code, ContentFormat editor, boolean offered) {
        var board = new Board(group, code, new BoardSettings("사진 " + code, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0,
                true, BoardVoting.OFF, false, false,
                new BoardAttachments(true, 3, 100, "txt,png", false, ImagePosition.TOP, 800, false),
                new BoardEditor(editor, 1), new NewMark(24), "basic"));
        board.changePhotoFilter(offered);
        return boardRepository.save(board);
    }

    private static String path(Board board) {
        return "/boards/" + board.getCode();
    }

    private static Part photo() throws Exception {
        return new Part("files", "사진.png", "image/png", png(40, 30));
    }

    private long writeWith(HttpClient client, Board board, Map<String, String> fields, Part... files) throws Exception {
        var write = path(board) + "/write";
        return postId(submitMultipart(client, write, write, fields, List.of(files)));
    }

    private boolean hasPhoto(long article) {
        return summaries.findById(article).orElseThrow().hasPhoto();
    }

    @Test
    void aBoardThatDoesNotOfferItShowsNothingOfItButKeepsWhichPostsHaveOne() throws Exception {
        var board = board("photo_off", ContentFormat.TEXT, false);
        var writer = member("photo-writer");
        assertThat(hasPhoto(writeWith(writer, board, fields("사진 든 글", "내용", false), photo()))).isTrue();
        assertThat(hasPhoto(write(writer, board, "글자뿐인 글", "내용"))).isFalse();
        assertThat(page(writer, path(board) + "?photos=true")).contains("사진 든 글", "글자뿐인 글").doesNotContain("photo-filter");
    }

    @Test
    void onlyPostsWithAPictureAreListedWithTheirCategoryAndSearch() throws Exception {
        var board = board("photo_on", ContentFormat.TEXT, true);
        board.changeCategoryMode(CategoryMode.OPTIONAL);
        board = boardRepository.save(board);
        long server = categories.save(new BoardCategory(board.getId(), "서버", 0)).getId();
        var writer = member("photo-writer");
        var filed = fields("서버 사진 글", "공통낱말", false);
        filed.put("extras[category]", "서버");
        writeWith(writer, board, filed, photo());
        writeWith(writer, board, fields("분류 없는 사진 글", "공통낱말", false), photo());
        writeWith(writer, board, fields("파일만 있는 글", "공통낱말", false),
                new Part("files", "메모.txt", "text/plain", "메모".getBytes(StandardCharsets.UTF_8)));
        long notice = write(writer, board, "글자뿐인 공지", "공통낱말");
        jdbcTemplate.update("UPDATE articles SET is_notice = TRUE WHERE id = ?", notice);

        assertThat(page(writer, path(board))).contains("서버 사진 글", "파일만 있는 글", "글자뿐인 공지",
                "href=\"" + path(board) + "?photos=true\"");
        for (var reader : List.of(writer, browser())) {
            assertThat(page(reader, path(board) + "?photos=true")).contains("서버 사진 글", "분류 없는 사진 글",
                            "<span class=\"sr-only\">전체 글</span> 2</span>", "name=\"photos\" value=\"true\"",
                            path(board) + "?category=" + server + "&amp;photos=true")
                    .doesNotContain("파일만 있는 글", "글자뿐인 공지");
        }
        assertThat(page(writer, path(board) + "?photos=true&category=" + server)).contains("서버 사진 글",
                "href=\"" + path(board) + "?category=" + server + "\"").doesNotContain("분류 없는 사진 글");
        var search = "&field=TITLE_CONTENT&q=" + URLEncoder.encode("공통낱말", StandardCharsets.UTF_8);
        assertThat(page(writer, path(board) + "?photos=true" + search)).contains("서버 사진 글", "분류 없는 사진 글",
                "검색 결과").doesNotContain("파일만 있는 글");
        assertThat(page(writer, path(board) + "?photos=false" + search)).contains("파일만 있는 글");

        for (int i = 0; i < 5; i++) {
            writeWith(writer, board, fields("더 쓴 사진 글 " + i, "내용", false), photo());
        }
        assertThat(page(writer, path(board) + "?photos=true")).contains("?page=2&amp;photos=true").doesNotContain("서버 사진 글");
        assertThat(page(writer, path(board) + "?photos=true&page=2")).contains("서버 사진 글", "분류 없는 사진 글");
    }

    @Test
    void takingThePictureOffOrPuttingOneInChangesIt() throws Exception {
        var board = board("photo_edit", ContentFormat.TEXT, true);
        var writer = member("photo-writer");
        long article = writeWith(writer, board, fields("고칠 글", "내용", false), photo());
        var edit = path(board) + "/" + article + "/edit";
        var without = fields("고칠 글", "내용", false);
        without.put("removeFiles", jdbcTemplate.queryForObject("SELECT id FROM article_attachments WHERE article_id = ?",
                String.class, article));
        postId(submitMultipart(writer, edit, edit, without, List.of()));
        assertThat(hasPhoto(article)).isFalse();
        postId(submitMultipart(writer, edit, edit, fields("고칠 글", "내용", false), List.of(photo())));
        assertThat(hasPhoto(article)).isTrue();
    }

    @Test
    void aWebEditorImageCountsAndACopyKeepsIt() throws Exception {
        var board = board("photo_rich", ContentFormat.RICH, true);
        var target = board("photo_copy", ContentFormat.RICH, true);
        var writer = member("photo-writer");
        long article = writeWith(writer, board, pictureFields("편집기 사진 글", editorImage(writer, board, png(4, 3))));
        assertThat(hasPhoto(article)).isTrue();

        for (var each : List.of(board, target)) {
            allow("BOARD", each.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
            allow("BOARD", each.getId(), AclPermission.READ, AclSubjectType.LEVEL, "1");
            allow("BOARD", each.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("photo-manager"));
        }
        var manager = member("photo-manager");
        var post = path(board) + "/" + article;
        submitForm(manager, post, post + "/copy", Map.of("target", target.getCode()));
        assertThat(page(manager, path(target) + "?photos=true")).contains("편집기 사진 글");
    }

    /** As in a search: that another member's secret post holds a picture is not told. */
    @Test
    void othersSecretPostsAreLeftOut() throws Exception {
        var board = board("photo_secret", ContentFormat.TEXT, true);
        var writer = member("photo-writer");
        long article = writeWith(writer, board, fields("잠근 사진 글", "내용", false), photo());
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", article);
        var row = "href=\"" + path(board) + "/" + article + "\"";
        assertThat(page(writer, path(board) + "?photos=true")).contains(row);
        assertThat(page(member("photo-other"), path(board) + "?photos=true")).doesNotContain(row);
        assertThat(page(browser(), path(board) + "?photos=true")).doesNotContain(row);
    }

    /** A list of one's own posts only is read another way, but narrows to the category and the pictures alike. */
    @Test
    void aBoardOfOwnPostsNarrowsToo() throws Exception {
        var board = board("photo_own", ContentFormat.TEXT, true);
        board.changeCategoryMode(CategoryMode.OPTIONAL);
        board = boardRepository.save(board);
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", board.getId());
        long server = categories.save(new BoardCategory(board.getId(), "서버", 0)).getId();
        var writer = member("photo-writer");
        var other = member("photo-other");
        var filed = fields("내 서버 사진 글", "본인낱말", false);
        filed.put("extras[category]", "서버");
        writeWith(writer, board, filed, photo());
        filed.put("title", "내 서버 글자 글");
        writeWith(writer, board, filed);
        writeWith(writer, board, fields("내 분류 없는 사진 글", "본인낱말", false), photo());
        filed.put("title", "남의 서버 사진 글");
        writeWith(other, board, filed, photo());

        var both = path(board) + "?photos=true&category=" + server;
        for (var list : List.of(both, both + "&field=TITLE_CONTENT&q=" + URLEncoder.encode("본인낱말", StandardCharsets.UTF_8))) {
            assertThat(page(writer, list)).as(list).contains("내 서버 사진 글")
                    .doesNotContain("내 서버 글자 글", "내 분류 없는 사진 글", "남의 서버 사진 글");
            assertThat(page(other, list)).as(list).contains("남의 서버 사진 글").doesNotContain("내 서버 사진 글");
        }
    }

    @Test
    void theAppIsToldAndNarrowsItsListToo() throws Exception {
        var board = board("photo_app", ContentFormat.TEXT, true);
        var writer = member("photo-writer");
        writeWith(writer, board, fields("앱 사진 글", "내용", false), photo());
        write(writer, board, "앱 글자 글", "내용");
        var token = appToken("photo-writer", PASSWORD);
        var api = "/api/v1/boards/photo_app";
        assertThat(JsonPath.<Boolean>read(appCall("GET", api, token, null).body(), "$.photoFilter")).isTrue();
        assertThat(JsonPath.<List<String>>read(appCall("GET", api + "/articles?photos=true", token, null).body(),
                "$.rows[*].title")).containsExactly("앱 사진 글");
        assertThat(JsonPath.<List<String>>read(appCall("GET", api + "/articles", token, null).body(),
                "$.rows[*].title")).containsExactly("앱 글자 글", "앱 사진 글");
    }
}
