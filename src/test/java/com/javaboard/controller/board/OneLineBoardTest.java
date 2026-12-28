package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 한줄 게시판 (skin "oneline"): a line is written above the list, changed and deleted in its own line and never opened
 * as a page; the post form pages are not there, a refused line comes back with its reason and text, and only the
 * author changes a line (a board manager may delete it). Usernames start with "oln-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OneLineBoardTest extends BoardWebTest {

    private static final String LIST = "/boards/oln_lines";
    private static final Pattern LINE_ID = Pattern.compile("^/boards/oln_\\w+(\\?page=\\d+)?#line-(\\d+)$");

    private Board lines;

    @BeforeAll
    void seed() {
        members(Map.of("oln-writer", "한줄작성자", "oln-other", "한줄이웃", "oln-manager", "한줄지기"));
        BoardGroup group = openGroup("oln_group", "한줄 그룹");
        lines = board(group, "oln_lines", "한줄", true);
        Board plain = board(group, "oln_plain", "일반", true);
        paged = board(group, "oln_paged", "한줄 두 줄씩", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id IN (?, ?)", OneLineBoardSkin.ID, lines.getId(), paged.getId());
        jdbcTemplate.update("UPDATE boards SET page_rows = 2 WHERE id = ?", paged.getId());
        for (var board : new Board[] {lines, plain, paged}) {
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("oln-manager"));
            grantDefaults("BOARD", board.getId());
        }
    }

    private long writeLine(HttpClient client, String text) throws Exception {
        var matcher = LINE_ID.matcher(location(submitForm(client, LIST, LIST + "/lines", Map.of("text", text))));
        assertThat(matcher.find()).isTrue();
        return Long.parseLong(matcher.group(2));
    }

    private Map<String, Object> stored(long id) {
        return jdbcTemplate.queryForMap("SELECT title, content FROM articles WHERE id = ?", id);
    }

    @Test
    void aLineIsWrittenChangedAndDeletedInTheList() throws Exception {
        var writer = member("oln-writer");
        var list = page(writer, LIST);
        assertThat(list).contains("id=\"line-form\"", "maxlength=\"" + OneLineBoardSkin.MAX_LENGTH + "\"", "/site-ui/board")
                .doesNotContain("write-link");

        long id = writeLine(writer, "  오늘 날씨가 좋네요  ");
        assertThat(stored(id)).containsEntry("TITLE", "오늘 날씨가 좋네요").containsEntry("CONTENT", "오늘 날씨가 좋네요");
        list = page(writer, LIST);
        assertThat(list).contains("id=\"line-" + id + "\"", "오늘 날씨가 좋네요", "한줄작성자", "line-edit-button",
                "id=\"line-edit-" + id + "\"", "line-delete-button").doesNotContain("secret-mark");
        assertThat(lastAudit("ARTICLE_CREATE")).containsEntry("TARGET_ID", String.valueOf(id));

        assertThat(location(submitForm(writer, LIST, LIST + "/lines/" + id, Map.of("text", "비가 오네요", "page", "2"))))
                .isEqualTo(LIST + "?page=2#line-" + id);
        assertThat(stored(id)).containsEntry("TITLE", "비가 오네요").containsEntry("CONTENT", "비가 오네요");

        assertThat(location(get(writer, LIST + "/" + id))).isEqualTo(LIST + "#line-" + id);
        var path = LIST + "/" + id + "/delete";
        assertThat(location(submitForm(writer, LIST, path, Map.of()))).isEqualTo(LIST + "?deleted");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Long.class, id)).isZero();
    }

    private Board paged;

    @Test
    void aLinkToALineOpensItsPageAndDeletingStaysThere() throws Exception {
        var writer = member("oln-writer");
        var list = "/boards/oln_paged";
        var ids = new java.util.ArrayList<Long>();
        for (var text : new String[] {"첫 줄", "둘째 줄", "셋째 줄", "넷째 줄", "다섯째 줄"}) {
            var matcher = LINE_ID.matcher(location(submitForm(writer, list, list + "/lines", Map.of("text", text))));
            assertThat(matcher.find()).isTrue();
            ids.add(Long.parseLong(matcher.group(2)));
        }
        // Newest first, two a page: 다섯째·넷째 on 1, 셋째·둘째 on 2, 첫 on 3.
        assertThat(location(get(writer, list + "/" + ids.get(4)))).isEqualTo(list + "#line-" + ids.get(4));
        assertThat(location(get(writer, list + "/" + ids.get(1)))).isEqualTo(list + "?page=2#line-" + ids.get(1));
        assertThat(location(get(writer, list + "/" + ids.get(0)))).isEqualTo(list + "?page=3#line-" + ids.get(0));
        assertThat(page(writer, list + "?page=2")).contains("name=\"page\" value=\"2\"");

        var path = list + "/" + ids.get(2) + "/delete";
        assertThat(location(submitForm(writer, list + "?page=2", path, Map.of("page", "2"))))
                .isEqualTo(list + "?deleted&page=2");
    }

    @Test
    void aRefusedLineComesBackWithItsReasonAndText() throws Exception {
        var writer = member("oln-writer");
        long before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE board_id = ?", Long.class, lines.getId());
        var tooLong = "가".repeat(OneLineBoardSkin.MAX_LENGTH + 1);
        for (var bad : Map.of("   ", "내용을 입력하세요.", tooLong, OneLineBoardSkin.MAX_LENGTH + "자 이하로 입력하세요.").entrySet()) {
            assertThat(location(submitForm(writer, LIST, LIST + "/lines", Map.of("text", bad.getKey()))))
                    .isEqualTo(LIST + "#line-form");
            assertThat(page(writer, LIST)).contains("id=\"line-form-error\"", bad.getValue(), "aria-invalid=\"true\"",
                    "value=\"" + bad.getKey().strip() + "\"");
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE board_id = ?", Long.class, lines.getId()))
                .isEqualTo(before);

        long id = writeLine(writer, "고칠 줄");
        assertThat(location(submitForm(writer, LIST, LIST + "/lines/" + id, Map.of("text", tooLong))))
                .isEqualTo(LIST + "#line-" + id);
        var list = page(writer, LIST);
        assertThat(list).contains("id=\"line-error-" + id + "\"", "value=\"" + tooLong + "\"")
                .doesNotContain("id=\"line-form-error\"");
        assertThat(stored(id)).containsEntry("TITLE", "고칠 줄");
    }

    @Test
    void onlyTheAuthorChangesALineAndAManagerMayDeleteIt() throws Exception {
        long id = writeLine(member("oln-writer"), "내 줄");
        var other = member("oln-other");
        assertThat(page(other, LIST)).contains("내 줄").doesNotContain("id=\"line-edit-" + id + "\"", "line-delete-button");
        assertThat(submitForm(other, LIST, LIST + "/lines/" + id, Map.of("text", "남의 줄")).statusCode()).isEqualTo(403);
        assertThat(submitForm(other, LIST, LIST + "/" + id + "/delete", Map.of()).statusCode()).isEqualTo(403);
        assertThat(stored(id)).containsEntry("TITLE", "내 줄");

        var manager = member("oln-manager");
        var list = page(manager, LIST);
        assertThat(list).contains("line-delete-button").doesNotContain("id=\"line-edit-" + id + "\"");
        assertThat(location(submitForm(manager, LIST, LIST + "/" + id + "/delete", Map.of()))).isEqualTo(LIST + "?deleted");
    }

    /** A line made a notice is above the lines and in its place, each with its own ids for its buttons. */
    @Test
    void aNoticeStaysInItsPlaceToo() throws Exception {
        var writer = member("oln-writer");
        long id = writeLine(writer, "공지가 된 줄");
        jdbcTemplate.update("UPDATE articles SET is_notice = TRUE WHERE id = ?", id);
        writeLine(writer, "공지 다음 줄");
        assertThat(page(writer, LIST)).satisfies(inOrder("id=\"notice-" + id + "\"", "id=\"notice-edit-" + id + "\"",
                "공지 다음 줄", "id=\"line-" + id + "\"", "id=\"line-edit-" + id + "\""));
        assertThat(location(get(writer, LIST + "/" + id))).isEqualTo(LIST + "#line-" + id);
    }

    @Test
    void postPagesAndLineAddressesBelongToTheirOwnSkin() throws Exception {
        var writer = member("oln-writer");
        long id = writeLine(writer, "글 화면 없음");
        for (var path : new String[] {LIST + "/write", LIST + "/" + id + "/reply", LIST + "/" + id + "/edit"}) {
            assertThat(get(writer, path).statusCode()).as(path).isEqualTo(404);
        }
        assertThat(submitForm(writer, LIST, LIST + "/write", fields("제목", "본문", false)).statusCode()).isEqualTo(404);
        assertThat(submitForm(writer, "/boards/oln_plain", "/boards/oln_plain/lines", Map.of("text", "한 줄")).statusCode())
                .isEqualTo(404);
        assertThat(get(browser(), LIST).body()).doesNotContain("id=\"line-form\"");
    }

    /** Another class's board may come first here; which one it is, BoardShortcutsTest checks. */
    @Test
    void aOneLineBoardStandsBeforeTheAttendanceCheckAmongTheIcons() throws Exception {
        for (var client : new HttpClient[] {browser(), member("oln-writer")}) {
            assertThat(page(client, "/boards/oln_plain")).containsPattern(
                    "(?s)id=\"quick-icons\"[^>]*>\\s*<a [^>]*href=\"/boards/\\w+\" title=\"[^\"]+\"[^>]*>\\s*<svg.*id=\"attendance-link\"");
        }
    }
}
