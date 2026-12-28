package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardCategoryRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;

/**
 * The fields of a post in the app's lists (home, recent posts, a board and the notices of other boards above it): names,
 * types and values. The web's rows are sent as they are, and an app in a store cannot be changed with the server, so
 * renaming one or changing its type there breaks the app; a new field does not. An empty value (null, false, 0) is left
 * out, which the app reads as empty, and so is what only the web shows. Usernames start with "appfield-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppArticleListFieldsTest extends BoardWebTest {

    @Autowired
    private BoardCategoryRepository categories;

    private String token;
    private long post;
    private long reply;
    private long plain;
    private int category;
    private String icon;

    /** MemberIconTest counts every icon there is in the shared database. */
    @AfterAll
    void takeTheIconAway() throws Exception {
        assertThat(appCall("DELETE", "/api/v1/me/icon", token, null).statusCode()).isEqualTo(200);
    }

    /** A post with something in every field, a reply to it, and a post that leaves empty what may be. */
    @BeforeAll
    void seed() throws Exception {
        members(Map.of("appfield-writer", "필드쓴이", "appfield-reader", "필드읽은이"));
        var group = openGroup("appfield_group", "앱 필드 그룹");
        allow("BOARD_GROUP", group.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("appfield-reader"));
        var board = new Board(group, "appfield_board", new BoardSettings("앱 필드 게시판", null, 10, DeletedCommentDisplay.SHOW_TEXT, 0, true,
                new BoardVoting(true, true, true), true, true, BoardAttachments.OFF, new BoardEditor(ContentFormat.TEXT, 1024),
                NewMark.DEFAULT, BoardSettings.DEFAULT_SKIN, BoardSettings.DEFAULT_SKIN, true));
        board.changeCategoryMode(CategoryMode.OPTIONAL);
        board = boardRepository.save(board);
        board(group, "appfield_sibling", "앱 필드 옆 게시판", true);
        category = categories.save(new BoardCategory(board.getId(), "앱 분류", 0)).getId().intValue();

        token = appToken("appfield-writer", PASSWORD);
        var saved = appMultipart("POST", "/api/v1/me/icon", token, List.of(new Part("file", "icon", "image/png", png(40, 20))));
        icon = JsonPath.read(saved.body(), "$.iconUrl");

        var fields = new LinkedHashMap<>(fields("모두 채운 글", "내용", false));
        fields.put("extras[category]", "앱 분류");
        post = postId(submitForm(member("appfield-writer"), "/boards/appfield_board/write", "/boards/appfield_board/write", fields));
        var reader = appToken("appfield-reader", PASSWORD);
        var path = "/api/v1/boards/appfield_board/articles/" + post;
        assertThat(appCall("POST", path + "/comments", reader, "{\"content\":\"댓글을 답니다\"}").statusCode()).isEqualTo(201);
        var vote = appCall("PUT", path + "/vote", reader, "{\"type\":\"UP\"}");
        assertThat(vote.statusCode()).as(vote.body()).isEqualTo(200);
        var manager = member("appfield-reader");
        reply = reply(manager, board, post, "답글");
        plain = write(manager, board, "비운 글", "내용");
        var view = "/boards/appfield_board/" + post;
        submitForm(manager, view, view + "/global-notice", Map.of("scope", "GROUP", "startsAt", "", "endsAt", ""));
    }

    @Test
    void theHomeAndRecentPostsHaveTheirBoardAndThePost() throws Exception {
        for (var list : Map.of("/api/v1/home", "$.recent", "/api/v1/recent", "$.rows").entrySet()) {
            var rows = rows(list.getKey(), list.getValue());
            assertFull(inBoard(rows, post));
            assertThat(inBoard(rows, reply)).as(list.getKey()).containsEntry("depth", 1);
            assertPlain(inBoard(rows, plain));
        }
    }

    @Test
    void aNoticeOfAnotherBoardHasItsBoardAndThePost() throws Exception {
        assertFull(inBoard(rows("/api/v1/boards/appfield_sibling/articles", "$.globalNotices"), post));
    }

    @Test
    void aBoardsRowIsThePostItself() throws Exception {
        var rows = rows("/api/v1/boards/appfield_board/articles", "$.rows");
        assertThat(rows).hasSize(3);
        var full = row(rows, post);
        assertFull(full);
        assertThat(full).containsEntry("mine", true);
        assertThat(row(rows, reply)).containsEntry("depth", 1).doesNotContainKey("mine");
        assertPlain(row(rows, plain));
    }

    /** JSON numbers are read as Integer and texts as String, so a value of another type is not equal. */
    private void assertFull(Map<String, Object> row) {
        assertCommon(row);
        assertThat(row).containsEntry("title", "모두 채운 글").containsEntry("author", "필드쓴이")
                .containsEntry("comments", 1).containsEntry("recommends", 1).doesNotContainKey("depth")
                .containsEntry("authorIcon", icon).containsEntry("categoryId", category);
    }

    private void assertPlain(Map<String, Object> row) {
        assertCommon(row);
        assertThat(row).containsEntry("title", "비운 글").containsEntry("author", "필드읽은이")
                .doesNotContainKeys("depth", "comments", "recommends", "authorIcon", "categoryId");
    }

    private static void assertCommon(Map<String, Object> row) {
        assertThat(row).containsEntry("fresh", true).doesNotContainKeys("notice", "disrecommends", "secret")
                .doesNotContainKeys("number", "authorGone", "authorLevel")
                .doesNotContainValue(null).doesNotContainValue(false).doesNotContainValue(0);
        assertThat(row.get("date")).as("date").asInstanceOf(STRING).isNotBlank();
        assertThat(row.get("authorKey")).as("authorKey").asInstanceOf(STRING).isNotBlank();
    }

    private List<Map<String, Object>> rows(String path, String list) throws Exception {
        var answer = appCall("GET", path, token, null);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return JsonPath.read(answer.body(), list);
    }

    /** The post of a row that also names its board, which is checked here. */
    private static Map<String, Object> inBoard(List<Map<String, Object>> rows, long id) {
        var found = rows.stream().filter(each -> each.get("article") instanceof Map<?, ?> article
                && article.get("id").equals((int) id)).findFirst();
        assertThat(found).as("post %d in %s", id, rows).isPresent();
        assertThat(found.get()).containsEntry("boardCode", "appfield_board").containsEntry("boardName", "앱 필드 게시판");
        assertThat(found.get().get("boardId")).as("boardId").isInstanceOf(Integer.class);
        return JsonPath.read(found.get(), "$.article");
    }

    private static Map<String, Object> row(List<Map<String, Object>> rows, long id) {
        var found = rows.stream().filter(each -> each.get("id").equals((int) id)).findFirst();
        assertThat(found).as("post %d in %s", id, rows).isPresent();
        return found.get();
    }
}
