package com.javaboard.config;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A visitor's public pages carry an ETag and are answered with 304 when unchanged; members' pages stay uncached.
 * Usernames start with "etag-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VisitorPageEtagsTest extends BoardWebTest {

    private Board board;
    private long article;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("etag-writer", "이태그"));
        board = board(openGroup("etag_group", "태그 그룹"), "etag_board", "태그 게시판", true);
        article = write(member("etag-writer"), board, "바뀌지 않는 글", "내용");
    }

    private HttpResponse<String> visit(String path, String etag) throws Exception {
        var request = htmlRequest(path).GET();
        if (etag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, etag);
        }
        return browser().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void anUnchangedPageIsNotSentAgainToAVisitor() throws Exception {
        for (var path : List.of("/", "/boards/etag_board", "/boards/etag_board/" + article)) {
            var first = visit(path, null);
            assertThat(first.statusCode()).as(path).isEqualTo(200);
            var etag = first.headers().firstValue(HttpHeaders.ETAG).orElseThrow(() -> new AssertionError("no ETag on " + path));
            assertThat(first.headers().firstValue(HttpHeaders.CACHE_CONTROL)).as(path).hasValue("private, no-cache");
            var again = visit(path, etag);
            assertThat(again.statusCode()).as(() -> path + " " + difference(first.body(), again.body())).isEqualTo(304);
            assertThat(again.body()).isEmpty();
        }
        // A changed page is sent whole.
        var list = visit("/boards/etag_board", null);
        write(member("etag-writer"), board, "새 글", "내용");
        var changed = visit("/boards/etag_board", list.headers().firstValue(HttpHeaders.ETAG).orElseThrow());
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(changed.body()).contains("새 글");
    }

    @Test
    void theTaggedPageIsStillGzipped() throws Exception {
        var path = "/boards/etag_board/" + article;
        var zipped = browser().send(htmlRequest(path).GET().header(HttpHeaders.ACCEPT_ENCODING, "gzip").build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(zipped.statusCode()).isEqualTo(200);
        assertThat(zipped.headers().firstValue(HttpHeaders.CONTENT_ENCODING)).as("a strong ETag stopped Tomcat's gzip")
                .hasValue("gzip");
        var etag = zipped.headers().firstValue(HttpHeaders.ETAG).orElseThrow();
        assertThat(etag).startsWith("W/\"");
        assertThat(visit(path, etag.substring(2)).statusCode()).as("the tag without W/ matches too").isEqualTo(304);
    }

    private static String difference(String a, String b) {
        var left = a.lines().toList();
        var right = b.lines().toList();
        for (int i = 0; i < Math.min(left.size(), right.size()); i++) {
            if (!left.get(i).equals(right.get(i))) {
                return left.get(i).strip() + " <> " + right.get(i).strip();
            }
        }
        return "same lines";
    }

    @Test
    void membersPagesAndOtherPagesStayUncached() throws Exception {
        var member = member("etag-writer");
        var mine = get(member, "/boards/etag_board/" + article);
        assertThat(mine.headers().firstValue(HttpHeaders.ETAG)).isEmpty();
        assertThat(mine.headers().firstValue(HttpHeaders.CACHE_CONTROL).orElseThrow()).contains("no-store");
        var login = visit("/login", null);
        assertThat(login.headers().firstValue(HttpHeaders.ETAG)).isEmpty();
        assertThat(login.headers().firstValue(HttpHeaders.CACHE_CONTROL).orElseThrow()).contains("no-store");
    }
}
