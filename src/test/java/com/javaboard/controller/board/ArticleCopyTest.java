package com.javaboard.controller.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.service.board.ArticleCopyNote;
import com.javaboard.service.editor.RichDocuments;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Board managers copying and moving posts: only to other boards they manage (move is chosen at first), a copy keeps the
 * author, text, times, counts, votes, comments, files and poll, a move then deletes the original (never with replies),
 * and the comment saying where it came from follows the site setting. Usernames start with "copy-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ArticleCopyTest extends BoardWebTest {

    private Board source;
    private Board target;
    private Board other;

    @BeforeAll
    void seed() {
        members(Map.of("copy-author", "복사쓴이", "copy-commenter", "복사댓글", "copy-manager", "복사지기", "copy-voter", "복사투표"));
        var group = openGroup("copy_group", "복사 그룹");
        source = board(group, "copy_src", "복사 원본");
        target = board(group, "copy_dst", "복사 대상");
        other = board(group, "copy_other", "남의 게시판");
        for (var board : List.of(source, target)) {
            allow("BOARD", board.getId(), AclPermission.DOWNLOAD, AclSubjectType.LEVEL, "2");
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("copy-manager"));
            grantDefaults("BOARD", board.getId());
        }
    }

    @AfterEach
    void noteOn() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", ArticleCopyNote.KEY);
    }

    private Board board(com.javaboard.domain.board.BoardGroup group, String code, String name) {
        return boardRepository.save(new Board(group, code, new BoardSettings(name, null, 5, DeletedCommentDisplay.SHOW_TEXT,
                0, true, BoardVoting.OFF, false, true,
                new BoardAttachments(true, 3, 100, "", false, ImagePosition.BOTTOM, 200, false))));
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private HttpResponse<String> copy(HttpClient client, long id, Board to, boolean move) throws Exception {
        var path = post(source, id) + "/copy";
        return submitForm(client, path, path, Map.of("target", to.getCode(), "move", String.valueOf(move)));
    }

    private long postWithFile(String title) throws Exception {
        return postWithFile(title, Map.of());
    }

    private long postWithFile(String title, Map<String, ?> more) throws Exception {
        var fields = new LinkedHashMap<String, Object>(fields(title, "복사할 내용", false));
        fields.putAll(more);
        var path = "/boards/" + source.getCode() + "/write";
        return postId(submitMultipart(member("copy-author"), path, path, fields,
                List.of(new Part("files", "note.txt", "text/plain", "파일 내용".getBytes(StandardCharsets.UTF_8)))));
    }

    private List<Map<String, Object>> comments(long article) {
        return jdbcTemplate.queryForList("SELECT id, parent_id, author_id, content FROM article_comments WHERE article_id = ? "
                + "ORDER BY id", article);
    }

    @Test
    void aCopyKeepsTheAuthorTextCountsCommentsFilesAndPollAndSaysWhereItCameFrom() throws Exception {
        var author = member("copy-author");
        var poll = new LinkedHashMap<String, Object>();
        poll.put("poll.title", "복사 투표");
        poll.put("poll.startsAt", "");
        poll.put("poll.endsAt", java.time.LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(1)),
                java.time.ZoneId.of("Asia/Seoul")).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")));
        poll.put("poll.options", List.of("가", "나"));
        poll.put("poll.multiple", false);
        poll.put("poll.maxChoices", "");
        poll.put("poll.resultVisibility", "ALWAYS");
        long article = postWithFile("복사할 글", poll);
        var firstOption = jdbcTemplate.queryForObject("SELECT o.id FROM poll_options o JOIN polls p ON p.id = o.poll_id "
                + "WHERE p.article_id = ? AND o.position = 0", Long.class, article);
        submitForm(member("copy-voter"), post(source, article), post(source, article) + "/poll/vote",
                Map.of("option", String.valueOf(firstOption)));
        var commenter = member("copy-commenter");
        submitForm(commenter, post(source, article), post(source, article) + "/comments", Map.of("content", "복사 첫 댓글"));
        var parent = comments(article).getFirst().get("ID");
        submitForm(author, post(source, article), post(source, article) + "/comments",
                Map.of("content", "복사 답 댓글", "parentId", String.valueOf(parent)));
        jdbcTemplate.update("INSERT INTO article_votes (article_id, user_id, board_id, vote_type, created_at) VALUES (?, ?, ?, 'UP', ?)",
                article, Long.valueOf(userId("copy-voter")), source.getId(), Timestamp.from(Instant.now()));

        var manager = member("copy-manager");
        assertThat(page(manager, post(source, article))).contains("class=\"copy-link ");
        assertThat(page(author, post(source, article))).doesNotContain("copy-link");
        assertThat(page(manager, post(source, article) + "/copy")).as("the board it is on is no place to go")
                .contains("value=\"copy_dst\"").doesNotContain("value=\"copy_src\"", "value=\"copy_other\"");
        assertThat(get(author, post(source, article) + "/copy").statusCode()).isEqualTo(403);

        jdbcTemplate.update("UPDATE articles SET recommend_count = 1, view_count = 7, mcp_client_id = 71 WHERE id = ?", article);
        jdbcTemplate.update("UPDATE article_comments SET mcp_client_id = 72 WHERE id = ?", parent);
        long copied = postId(copy(manager, article, target, false));
        var original = jdbcTemplate.queryForMap("SELECT author_id, title, content, created_at, updated_at FROM articles WHERE id = ?", article);
        var copy = jdbcTemplate.queryForMap("SELECT board_id, author_id, title, content, created_at, updated_at, thread_no, "
                + "recommend_count, view_count FROM articles WHERE id = ?", copied);
        assertThat(copy).containsEntry("BOARD_ID", target.getId()).containsEntry("AUTHOR_ID", original.get("AUTHOR_ID"))
                .containsEntry("TITLE", "복사할 글").containsEntry("CREATED_AT", original.get("CREATED_AT"))
                .containsEntry("THREAD_NO", -copied).containsEntry("RECOMMEND_COUNT", 1).containsEntry("VIEW_COUNT", 7);
        assertThat(copy.get("UPDATED_AT")).isEqualTo(original.get("UPDATED_AT"));

        var copiedComments = comments(copied);
        assertThat(copiedComments).extracting(row -> row.get("CONTENT"))
                .containsExactly("복사 첫 댓글", "복사 답 댓글", "이 게시물은 복사 원본 게시판에서 복사되었습니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT mcp_client_id FROM articles WHERE id = ?", Long.class, copied))
                .as("the AI app it was written with stays on record").isEqualTo(71L);
        assertThat(jdbcTemplate.queryForList("SELECT mcp_client_id FROM article_comments WHERE article_id = ? ORDER BY id",
                Long.class, copied)).containsExactly(72L, null, null);
        assertThat(copiedComments.get(1).get("PARENT_ID")).isEqualTo(copiedComments.getFirst().get("ID"));
        assertThat(copiedComments.get(2).get("AUTHOR_ID")).isEqualTo(Long.valueOf(userId("copy-manager")));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_votes WHERE article_id = ?", Integer.class, copied))
                .isEqualTo(1);

        var files = jdbcTemplate.queryForList("SELECT id, stored_name FROM article_attachments WHERE article_id IN (?, ?) "
                + "ORDER BY article_id", article, copied);
        assertThat(files).hasSize(2);
        assertThat(files.get(0).get("STORED_NAME")).isNotEqualTo(files.get(1).get("STORED_NAME"));
        var download = get(manager, post(target, copied) + "/files/" + files.get(1).get("ID"));
        assertThat(download.statusCode()).isEqualTo(200);
        assertThat(download.body()).isEqualTo("파일 내용");

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM poll_votes v JOIN polls p ON p.id = v.poll_id "
                + "WHERE p.article_id = ?", Integer.class, copied)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForList("SELECT o.label FROM poll_options o JOIN polls p ON p.id = o.poll_id "
                + "WHERE p.article_id = ? ORDER BY o.position", String.class, copied)).containsExactly("가", "나");
        assertThat(lastAudit("ARTICLE_COPY")).containsEntry("TARGET_ID", String.valueOf(copied));
        assertThat(lastAudit("ARTICLE_COPY").get("DETAIL").toString()).contains("from=copy_src/" + article);
        assertThat(page(manager, post(target, copied))).contains("복사할 글", "복사 첫 댓글");
    }

    @Test
    void movingIsChosenAtFirstAndTheOnlyOtherBoardToo() throws Exception {
        var path = post(source, write(member("copy-author"), source, "잘못 올린 글", "본문")) + "/copy";
        var form = page(member("copy-manager"), path);
        assertThat(form).containsPattern("<input type=\"radio\" value=\"true\"[^>]* checked=\"checked\"")
                .doesNotContainPattern("<input type=\"radio\" value=\"false\"[^>]* checked")
                .contains("<option value=\"copy_dst\" selected=\"selected\"")
                .doesNotContain("게시판을 고르세요");

        members(Map.of("copy-many", "복사여럿"));
        for (var board : List.of(source, target, other)) {
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("copy-many"));
        }
        assertThat(page(member("copy-many"), path)).as("several: nothing is chosen for them")
                .contains("게시판을 고르세요", "value=\"copy_dst\"", "value=\"copy_other\"")
                .doesNotContainPattern("<option value=\"copy_[a-z]+\"[^>]* selected");
    }

    @Test
    void aManagerWithNoOtherBoardIsNotOfferedIt() throws Exception {
        members(Map.of("copy-single", "복사하나만"));
        allow("BOARD", source.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("copy-single"));
        long article = write(member("copy-author"), source, "옮길 곳이 없는 글", "본문");
        var single = member("copy-single");
        assertThat(page(single, post(source, article))).contains("삭제").doesNotContain("copy-link");
        assertThat(get(single, post(source, article) + "/copy").statusCode()).isEqualTo(403);
        assertThat(submitForm(single, post(source, article), post(source, article) + "/copy",
                Map.of("target", target.getCode(), "move", "true")).statusCode()).isEqualTo(403);
        assertThat(page(member("copy-manager"), post(source, article))).contains("옮길 곳이 없는 글");
    }

    @Test
    void aMoveDeletesTheOriginalOnlyWithoutRepliesAndOnlyBetweenManagedBoards() throws Exception {
        var manager = member("copy-manager");
        long replied = write(member("copy-author"), source, "답글 있는 글", "본문");
        reply(member("copy-commenter"), source, replied, "답글");
        assertThat(copy(manager, replied, target, true).body()).contains("답글이 달린 글은 이동할 수 없습니다.");
        assertThat(copy(manager, replied, other, false).body()).contains("관리하는 게시판으로만 복사·이동할 수 있습니다.");
        assertThat(copy(manager, replied, source, true).body()).contains("다른 게시판을 고르세요.");
        assertThat(copy(manager, replied, source, false).body()).as("a second one of the same post").contains("다른 게시판을 고르세요.");

        long article = postWithFile("옮길 글");
        var storedName = jdbcTemplate.queryForObject("SELECT stored_name FROM article_attachments WHERE article_id = ?",
                String.class, article);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = ?", ArticleCopyNote.KEY);
        long moved = postId(copy(manager, article, target, true));

        var oldAddress = get(manager, post(source, article) + "?cpage=1");
        assertThat(oldAddress.statusCode()).as("the old address leads to the moved post").isEqualTo(301);
        assertThat(oldAddress.headers().firstValue("Location").orElseThrow()).endsWith(post(target, moved) + "?cpage=1");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_attachments WHERE article_id = ?", Integer.class,
                article)).isZero();
        var file = jdbcTemplate.queryForMap("SELECT id, stored_name FROM article_attachments WHERE article_id = ?", moved);
        assertThat(file.get("STORED_NAME")).isNotEqualTo(storedName);
        assertThat(get(manager, post(target, moved) + "/files/" + file.get("ID")).body()).isEqualTo("파일 내용");
        assertThat(comments(moved)).isEmpty();
        assertThat(lastAudit("ARTICLE_MOVE").get("DETAIL").toString()).contains("board=copy_dst", "from=copy_src/" + article);

        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", ArticleCopyNote.KEY);
        long back = write(member("copy-author"), source, "다시 옮길 글", "본문");
        long movedAgain = postId(copy(manager, back, target, true));
        assertThat(comments(movedAgain)).extracting(row -> row.get("CONTENT"))
                .containsExactly("이 게시물은 복사 원본 게시판에서 이동되었습니다.");
    }

    @Test
    void aMovedPostKeepsItsScrapsAndEveryOldAddressLeadsToWhereItIsNow() throws Exception {
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE id IN (?, ?)", source.getId(), target.getId());
        var manager = member("copy-manager");
        var reader = member("copy-voter");
        long article = write(member("copy-author"), source, "스크랩된 채 옮길 글", "본문");
        var scrapPath = post(source, article);
        assertThat(location(submitForm(reader, scrapPath, scrapPath + "/scrap", Map.of()))).startsWith(scrapPath);
        long moved = postId(copy(manager, article, target, true));
        assertThat(jdbcTemplate.queryForList("SELECT article_id, board_id FROM article_scraps WHERE user_id = ?",
                Long.valueOf(userId("copy-voter")))).as("the scrap follows the post")
                .containsExactly(Map.of("ARTICLE_ID", moved, "BOARD_ID", target.getId()));
        assertThat(page(reader, "/my/scraps")).contains("스크랩된 채 옮길 글");

        // Moved again (back): the first address leads to where it is now, the second too.
        var path = post(target, moved) + "/copy";
        long movedBack = postId(submitForm(manager, path, path, Map.of("target", source.getCode(), "move", "true")));
        for (var old : new String[] {post(source, article), post(target, moved)}) {
            var answer = get(manager, old);
            assertThat(answer.statusCode()).isEqualTo(301);
            assertThat(answer.headers().firstValue("Location").orElseThrow()).endsWith(post(source, movedBack));
        }

        // Deleting the post ends its old addresses.
        jdbcTemplate.update("UPDATE boards SET use_scrap = false WHERE id IN (?, ?)", source.getId(), target.getId());
        submitForm(manager, post(source, movedBack), post(source, movedBack) + "/delete", Map.of());
        assertThat(get(manager, post(source, article)).statusCode()).isEqualTo(404);
        assertThat(get(manager, post(source, 999_999_999L)).statusCode()).as("never a post").isEqualTo(404);
    }

    @Test
    void theNoteOnAMovedPostIsNobodysOwnComment() throws Exception {
        var manager = member("copy-manager");
        var author = member("copy-author");
        long moved = postId(copy(manager, write(author, source, "안내만 달린 글", "본문"), target, true));
        long note = noteOn(moved);
        assertThat(page(manager, "/my/comments")).as("not one the manager wrote").doesNotContain("안내만 달린 글");
        submitForm(author, post(target, moved), post(target, moved) + "/delete", Map.of());
        assertThat(get(author, post(target, moved)).statusCode()).as("the author may delete the post").isEqualTo(404);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE id = ?", Integer.class, note)).isZero();

        // The manager's own words from now on: a comment like any other.
        long answered = postId(copy(manager, write(author, source, "안내를 고친 글", "본문"), target, true));
        var comment = post(target, answered) + "/comments/" + noteOn(answered);
        submitForm(manager, post(target, answered), comment + "/edit", Map.of("content", "여기가 맞아 옮겼습니다"));
        assertThat(page(manager, "/my/comments")).contains("여기가 맞아 옮겼습니다");
        submitForm(author, post(target, answered), post(target, answered) + "/delete", Map.of());
        assertThat(get(author, post(target, answered)).statusCode()).as("others commented").isEqualTo(200);
    }

    private long noteOn(long article) {
        return jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ? AND is_note = TRUE", Long.class, article);
    }

    @Test
    void aCopiedDocumentShowsTheCopiesOfItsImages() {
        var doc = "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"image\",\"attrs\":{\"id\":5,\"alt\":\"a\"}}]},"
                + "{\"type\":\"image\",\"attrs\":{\"id\":6}}]}";
        assertThat(RichDocuments.renumberImages(doc, Map.of(5L, 50L))).contains("\"id\":50", "\"id\":6")
                .doesNotContain("\"id\":5,");
    }

    /** The post's own page sends the box by its button this way (site-ui/board.js). */
    @Test
    void sentInPlaceItSaysWhereThePostIsNowOrWhyItWasRefused() throws Exception {
        var manager = member("copy-manager");
        long article = postWithFile("상자로 옮길 글");
        assertThat(page(manager, post(source, article) + "/copy")).contains("copy-form", "copy-target", "copy-mode");

        var unchosen = copyInPlace(manager, article, "");
        assertThat(unchosen.statusCode()).isEqualTo(400);
        assertThat(unchosen.body()).contains("게시판을 고르세요.").doesNotContain("\"address\":\"");
        var notTheirs = copyInPlace(manager, article, other.getCode());
        assertThat(notTheirs.statusCode()).isEqualTo(403);
        assertThat(notTheirs.body()).contains("\"error\":\"");
        assertThat(copyInPlace(member("copy-author"), article, target.getCode()).statusCode()).isEqualTo(403);
        assertThat(get(manager, post(source, article)).statusCode()).as("nothing was moved").isEqualTo(200);

        var moved = copyInPlace(manager, article, target.getCode());
        assertThat(moved.statusCode()).isEqualTo(200);
        var now = jdbcTemplate.queryForObject("SELECT id FROM articles WHERE title = '상자로 옮길 글'", Long.class);
        assertThat(moved.body()).contains("\"address\":\"" + post(target, now) + "\"");
    }

    private HttpResponse<String> copyInPlace(HttpClient manager, long id, String board) throws Exception {
        var path = post(source, id);
        return submitMultipart(manager, "/", path + "/copy", Map.of("target", board, "move", "true"), List.of(),
                htmlRequest(path + "/copy").setHeader("Accept", "application/json"));
    }
}
