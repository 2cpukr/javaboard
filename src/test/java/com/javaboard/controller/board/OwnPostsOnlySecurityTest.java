package com.javaboard.controller.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: a board of own posts only (목록 범위 "본인 글만") opens a post to its author and the board's managers alone,
 * whether or not its posts are secret, in every way a post is reached. Usernames start with "ownp-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OwnPostsOnlySecurityTest extends BoardWebTest {

    private static final String TEXT = "zqown 본인만 볼 내용";

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("ownp-writer", "본인글쓴이", "ownp-other", "본인글남", "ownp-manager", "본인글담당"));
        board = board(openGroup("ownp_group", "본인 글 그룹"), "ownp_board", "본인 글만", true);
        grantDefaults("BOARD", board.getId());
        allow("BOARD", board.getId(), AclPermission.DOWNLOAD, AclSubjectType.LEVEL, "1");
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("ownp-manager"));
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN', secret_mode = 'OFF', use_attachment = true, "
                + "attachment_extensions = 'txt', use_recommend = true, use_scrap = true, use_report = true WHERE id = ?",
                board.getId());
    }

    private static String post(long id) {
        return "/boards/ownp_board/" + id;
    }

    private static void refused(HttpResponse<String> response, String what) {
        assertThat(response.statusCode()).as(what).isIn(403, 404);
        assertThat(response.body()).as(what).doesNotContain("zqown", "zqfile");
    }

    @Test
    void someoneElsesPostIsRefusedWhereverItIsReached() throws Exception {
        var writer = member("ownp-writer");
        var write = "/boards/ownp_board/write";
        long id = postId(submitMultipart(writer, write, write, fields("zqown 제목", TEXT, false),
                List.of(new Part("files", "zqfile.txt", "text/plain", TEXT.getBytes(StandardCharsets.UTF_8)))));
        var file = post(id) + "/files/" + jdbcTemplate.queryForObject(
                "SELECT id FROM article_attachments WHERE article_id = ?", Long.class, id);
        var app = "/api/v1/boards/ownp_board/articles/" + id;
        var other = member("ownp-other");

        for (HttpClient reader : List.of(browser(), other)) {
            refused(get(reader, post(id)), "the page");
            refused(get(reader, file), "its file");
        }
        refused(get(other, post(id) + "/report"), "the report page");
        for (var action : List.of("/vote", "/scrap", "/comments", "/report")) {
            // Some go back to the page with the refusal (302): what counts is that nothing is kept, checked below.
            assertThat(submitForm(other, write, post(id) + action, Map.of("type", "UP", "content", "남의 댓글",
                    "reason", "기타", "detail", "신고")).body()).as(action).doesNotContain("zqown", "zqfile");
        }
        var token = appToken("ownp-other", PASSWORD);
        for (var path : List.of(app, app + "/comments", app + "/report", "/api/v1" + file)) {
            refused(appCall("GET", path, token, null), path);
        }
        refused(appCall("PUT", app + "/scrap", token, null), "the app's scrap");
        for (var table : List.of("article_votes", "article_scraps", "article_comments", "board_reports")) {
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE article_id = ?", Long.class, id))
                    .as(table).isZero();
        }

        for (var reader : List.of(writer, member("ownp-manager"))) {
            assertThat(page(reader, post(id))).contains(TEXT, "zqfile.txt");
            assertThat(get(reader, file).statusCode()).isEqualTo(200);
        }
        assertThat(appCall("GET", app, appToken("ownp-writer", PASSWORD), null).body()).contains(TEXT);
    }

    /** The list shows a notice to everyone, so it opens for everyone. */
    @Test
    void aNoticeIsOpenToAll() throws Exception {
        long id = write(member("ownp-manager"), board, "모두에게 알림", "알리는 내용", true);
        assertThat(page(browser(), post(id))).contains("알리는 내용");
        assertThat(page(member("ownp-other"), post(id))).contains("알리는 내용");
    }

    /** A reply from before the board was made so: whoever asked still reads it, no one else does. */
    @Test
    void anEarlierReplyIsOpenToWhoAsked() throws Exception {
        var writer = member("ownp-writer");
        jdbcTemplate.update("UPDATE boards SET list_scope = 'ALL' WHERE id = ?", board.getId());
        long answer;
        try {
            long question = write(writer, board, "먼저 물은 글", "질문");
            answer = reply(member("ownp-manager"), board, question, "zqown 답글");
        } finally {
            jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", board.getId());
        }
        assertThat(page(writer, post(answer))).contains("zqown 답글");
        refused(get(member("ownp-other"), post(answer)), "to another member");
        refused(get(browser(), post(answer)), "to a visitor");
    }
}
