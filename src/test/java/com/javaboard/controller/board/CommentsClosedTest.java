package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "댓글 닫기" on one post ({@code CommentClosing}): once its author or a moderator closed the comments, nobody writes,
 * answers or changes one, on the web or in the app, until they are opened again. Usernames start with "ccl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CommentsClosedTest extends BoardWebTest {

    private static final String BUTTON = "comments-close-button";
    private static final String BY_AUTHOR = "글쓴이가 댓글을 닫았습니다.";
    private static final String BY_MANAGER = "관리자가 댓글을 닫았습니다.";

    @Autowired
    private ArticleCommentRepository comments;

    private Board talk;

    @BeforeAll
    void seed() {
        members(Map.of("ccl-writer", "닫는이", "ccl-reader", "다투는이", "ccl-manager", "닫는지기"));
        var group = openGroup("ccl_group", "댓글 닫기 그룹");
        talk = board(group, "ccl_talk", "댓글 닫기", true);
        grantDefaults("BOARD", talk.getId());
        authorsClose(talk);
        allow("BOARD", talk.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("ccl-manager"));
    }

    private void authorsClose(Board board) {
        jdbcTemplate.update("UPDATE boards SET author_closes_comments = TRUE, close_comments_from = 0 WHERE id = ?", board.getId());
    }

    private static String path(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private HttpResponse<String> close(HttpClient client, long id, boolean closed) throws Exception {
        return submitForm(client, path(talk, id), path(talk, id) + "/comments-closed", Map.of("closed", String.valueOf(closed)));
    }

    private void comment(HttpClient client, long id, String text) throws Exception {
        submitForm(client, path(talk, id), path(talk, id) + "/comments", Map.of("content", text));
    }

    private int count(long id) {
        return comments.findByArticle(talk.getId(), id).size();
    }

    private String closedBy(long id) {
        return jdbcTemplate.queryForObject("SELECT comments_closed FROM articles WHERE id = ?", String.class, id);
    }

    @Test
    void theAuthorClosesTheCommentsForEveryoneAndOpensThemAgain() throws Exception {
        var writer = member("ccl-writer");
        var reader = member("ccl-reader");
        var manager = member("ccl-manager");
        long id = write(writer, talk, "다툼이 난 글", "본문");
        comment(reader, id, "처음 단 댓글");
        long first = comments.findByArticle(talk.getId(), id).getFirst().getId();
        var changed = jdbcTemplate.queryForObject("SELECT updated_at FROM articles WHERE id = ?", java.sql.Timestamp.class, id);
        assertThat(page(reader, path(talk, id))).contains("comment-form").doesNotContain(BUTTON, BY_AUTHOR);
        assertThat(page(writer, path(talk, id))).contains(BUTTON, "댓글 닫기");

        close(writer, id, true);
        assertThat(closedBy(id)).isEqualTo("AUTHOR");
        assertThat(jdbcTemplate.queryForObject("SELECT updated_at FROM articles WHERE id = ?", java.sql.Timestamp.class, id))
                .as("not an edit").isEqualTo(changed);
        for (var client : List.of(writer, reader, manager, browser())) {
            assertThat(page(client, path(talk, id))).as("the comments stay, the forms go")
                    .contains("처음 단 댓글", BY_AUTHOR)
                    .doesNotContain("id=\"comment-form\"", "comment-reply-button", "comment-edit-button", "comment-sign-in", "댓글을 쓸 권한이 없습니다");
        }
        assertThat(page(writer, path(talk, id))).contains("댓글 열기");
        for (var client : List.of(writer, reader, manager)) {
            comment(client, id, "닫힌 뒤의 댓글");
        }
        submitForm(reader, path(talk, id), path(talk, id) + "/comments", Map.of("content", "닫힌 뒤의 답글", "parentId", String.valueOf(first)));
        submitForm(reader, path(talk, id), path(talk, id) + "/comments/" + first + "/edit", Map.of("content", "닫힌 뒤에 고침"));
        assertThat(count(id)).isEqualTo(1);
        assertThat(comments.findByArticle(talk.getId(), id).getFirst().getContent()).isEqualTo("처음 단 댓글");

        close(writer, id, false);
        assertThat(closedBy(id)).isNull();
        comment(reader, id, "다시 열린 뒤의 댓글");
        assertThat(count(id)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForList("SELECT detail FROM board_audit_logs WHERE action = 'ARTICLE_COMMENTS_CLOSE' "
                + "AND target_id = ? ORDER BY id", String.class, String.valueOf(id)))
                .containsExactly("username=ccl-writer, board=ccl_talk, closed=true", "username=ccl-writer, board=ccl_talk, closed=false");
    }

    /** Nobody closes a post only to get no comments: others must have written enough (게시판 설정, 10 at first). */
    @Test
    void theAuthorWaitsForEnoughCommentsOfOthers() throws Exception {
        var lively = board(openGroup("ccl_few_group", "닫기 개수 그룹"), "ccl_few", "닫기 개수", true);
        grantDefaults("BOARD", lively.getId());
        allow("BOARD", lively.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("ccl-manager"));
        assertThat(jdbcTemplate.queryForMap("SELECT author_closes_comments, close_comments_from FROM boards WHERE id = ?", lively.getId()))
                .containsEntry("AUTHOR_CLOSES_COMMENTS", false).containsEntry("CLOSE_COMMENTS_FROM", 10);
        jdbcTemplate.update("UPDATE boards SET author_closes_comments = TRUE, close_comments_from = 2 WHERE id = ?", lively.getId());
        var writer = member("ccl-writer");
        long id = write(writer, lively, "댓글이 모자란 글", "본문");
        var path = path(lively, id);
        var close = Map.of("closed", "true");
        submitForm(writer, path, path + "/comments", Map.of("content", "내가 단 댓글"));
        submitForm(writer, path, path + "/comments", Map.of("content", "내가 또 단 댓글"));
        submitForm(member("ccl-reader"), path, path + "/comments", Map.of("content", "남이 단 댓글"));
        var why = "다른 회원의 댓글이 2개 이상일 때 닫을 수 있습니다. 지금은 1개입니다.";
        assertThat(page(writer, path)).as("their own do not count").contains(why).doesNotContain(path + "/comments-closed");
        assertThat(submitForm(writer, path, path + "/comments-closed", close).statusCode()).isEqualTo(409);
        assertThat(closedBy(id)).isNull();
        var token = appToken("ccl-writer", PASSWORD);
        var post = "/api/v1/boards/ccl_few/articles/" + id;
        assertThat((String) JsonPath.read(appCall("GET", post, token, null).body(), "$.own.closeRefusal")).isEqualTo(why);

        // A moderator need not wait.
        var manager = member("ccl-manager");
        submitForm(manager, path, path + "/comments-closed", close);
        assertThat(closedBy(id)).isEqualTo("MANAGER");
        submitForm(manager, path, path + "/comments-closed", Map.of("closed", "false"));

        submitForm(member("ccl-reader"), path, path + "/comments", Map.of("content", "남이 또 단 댓글"));
        assertThat(page(writer, path)).doesNotContain(why).contains(path + "/comments-closed");
        submitForm(writer, path, path + "/comments-closed", close);
        assertThat(closedBy(id)).isEqualTo("AUTHOR");
        assertThat(appCall("GET", post, token, null).body()).as("opened again whatever the count").doesNotContain("closeRefusal");
    }

    /** One's own comment can still be taken back. */
    @Test
    void aCommentIsDeletedAfterClosing() throws Exception {
        var writer = member("ccl-writer");
        var reader = member("ccl-reader");
        long id = write(writer, talk, "지우는 글", "본문");
        comment(reader, id, "지울 댓글");
        long first = comments.findByArticle(talk.getId(), id).getFirst().getId();
        close(writer, id, true);
        submitForm(reader, path(talk, id), path(talk, id) + "/comments/" + first + "/delete", Map.of());
        assertThat(count(id)).isZero();
    }

    @Test
    void whatAManagerClosedOnlyAManagerOpens() throws Exception {
        var writer = member("ccl-writer");
        var manager = member("ccl-manager");
        long id = write(writer, talk, "관리자가 닫는 글", "본문");
        close(manager, id, true);
        assertThat(closedBy(id)).isEqualTo("MANAGER");
        assertThat(page(writer, path(talk, id))).contains(BY_MANAGER).doesNotContain(BUTTON);

        assertThat(close(writer, id, false).statusCode()).isEqualTo(403);
        assertThat(close(writer, id, true).statusCode()).as("nor makes it their own closing").isEqualTo(403);
        assertThat(closedBy(id)).isEqualTo("MANAGER");
        close(manager, id, false);
        assertThat(closedBy(id)).isNull();
    }

    @Test
    void nobodyElseClosesThem() throws Exception {
        long id = write(member("ccl-writer"), talk, "남의 글", "본문");
        assertThat(close(member("ccl-reader"), id, true).statusCode()).isEqualTo(403);
        assertThat(page(browser(), path(talk, id))).doesNotContain(BUTTON);
        assertThat(closedBy(id)).isNull();
    }

    /** 게시판 설정 "글쓴이가 댓글 닫기" (off at first): without it only moderators close, and an author still opens what they closed. */
    @Test
    void theBoardDecidesWhetherAuthorsClose() throws Exception {
        var quiet = board(openGroup("ccl_quiet_group", "닫기 끈 그룹"), "ccl_quiet", "닫기 끈", true);
        grantDefaults("BOARD", quiet.getId());
        allow("BOARD", quiet.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("ccl-manager"));
        var writer = member("ccl-writer");
        long id = write(writer, quiet, "설정이 꺼진 글", "본문");
        assertThat(page(writer, path(quiet, id))).doesNotContain(BUTTON);
        assertThat(submitForm(writer, path(quiet, id), path(quiet, id) + "/comments-closed", Map.of("closed", "true")).statusCode())
                .isEqualTo(403);
        assertThat(page(member("ccl-manager"), path(quiet, id))).contains(BUTTON);

        jdbcTemplate.update("UPDATE articles SET comments_closed = 'AUTHOR' WHERE id = ?", id);
        assertThat(page(writer, path(quiet, id))).contains("댓글 열기");
        submitForm(writer, path(quiet, id), path(quiet, id) + "/comments-closed", Map.of("closed", "false"));
        assertThat(closedBy(id)).isNull();
    }

    /** On a 1:1 문의 board the answers are comments, so nobody closes them. */
    @Test
    void aQuestionStaysOpenForItsAnswer() throws Exception {
        var ask = board(openGroup("ccl_ask_group", "닫기 문의 그룹"), "ccl_ask", "닫기 문의", true);
        grantDefaults("BOARD", ask.getId());
        authorsClose(ask);
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", ask.getId());
        var writer = member("ccl-writer");
        long id = write(writer, ask, "문의", "본문");
        assertThat(page(writer, path(ask, id))).doesNotContain(BUTTON);
        assertThat(submitForm(writer, path(ask, id), path(ask, id) + "/comments-closed", Map.of("closed", "true")).statusCode())
                .isEqualTo(403);
        assertThat(closedBy(id)).isNull();
    }

    @Test
    void theAppFollowsTheSameRules() throws Exception {
        var writer = appToken("ccl-writer", PASSWORD);
        var reader = appToken("ccl-reader", PASSWORD);
        long id = write(member("ccl-writer"), talk, "앱에서 닫는 글", "본문");
        var post = "/api/v1/boards/ccl_talk/articles/" + id;
        assertThat((Boolean) JsonPath.read(appCall("GET", post, writer, null).body(), "$.article.canCloseComments")).isTrue();
        assertThat(appCall("GET", post, reader, null).body()).doesNotContain("canCloseComments", "commentsClosed");
        assertThat(appCall("PUT", post + "/comments-closed", reader, null).statusCode()).isEqualTo(403);
        assertThat(appCall("PUT", post + "/comments-closed", null, null).statusCode()).isEqualTo(401);

        assertThat(appCall("PUT", post + "/comments-closed", writer, null).body()).isEqualTo("{\"closed\":true}");
        assertThat(appCall("PUT", post + "/comments-closed", writer, null).statusCode()).as("sent again").isEqualTo(200);
        var view = appCall("GET", post, reader, null).body();
        assertThat((String) JsonPath.read(view, "$.article.commentsClosed")).isEqualTo("AUTHOR");
        assertThat((Boolean) JsonPath.read(view, "$.permissions.comment")).as("older apps close their box too").isFalse();
        var refused = appCall("POST", post + "/comments", reader, "{\"content\":\"앱에서 단 댓글\"}");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains(BY_AUTHOR);

        assertThat(appCall("DELETE", post + "/comments-closed", writer, null).body()).isEqualTo("{\"closed\":false}");
        assertThat(appCall("POST", post + "/comments", reader, "{\"content\":\"앱에서 단 댓글\"}").statusCode()).isEqualTo(201);
    }

    /** A moved post keeps its quarrel closed. */
    @Test
    void aMovedPostStaysClosed() throws Exception {
        var other = board(openGroup("ccl_move_group", "닫기 이동 그룹"), "ccl_move", "닫기 이동", true);
        grantDefaults("BOARD", other.getId());
        allow("BOARD", other.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("ccl-manager"));
        long id = write(member("ccl-writer"), talk, "옮길 글", "본문");
        var manager = member("ccl-manager");
        close(manager, id, true);
        submitForm(manager, path(talk, id) + "/copy", path(talk, id) + "/copy", Map.of("target", "ccl_move", "move", "true"));
        assertThat(jdbcTemplate.queryForList("SELECT comments_closed FROM articles WHERE board_id = ?", String.class, other.getId()))
                .containsExactly("MANAGER");
    }
}
