package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.service.acl.AclRuleStore;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A collection seen again is cheap (the posts' text and files are not read again, an unchanged page and its pictures are
 * not sent again), and yet every change shows on the very next page. With the memory copies of a real server on.
 * Usernames start with "pcc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.settings.cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s", "javaboard.acl.rules-cache-ttl=60s",
        "javaboard.board.visitor-cache=true", "javaboard.attachment.picture-cache=60s"})
class PostCollectionCacheTest extends CollectionWebTest {

    private static final Pattern PICTURE = Pattern.compile("src=\"([^\"]+/image\\?size=small)\"");

    @Autowired
    private AclRuleStore rules;

    @Autowired
    private TransactionTemplate transactions;

    private Board board;
    /** The board whose rules a test takes away. */
    private Board changing;

    @BeforeAll
    void seed() {
        members(Map.of("pcc-writer", "모음빠른이", "pcc-changer", "모음바꾼이", "pcc-reader", "모음빠른독자"));
        board = withFiles("pcc_board");
        changing = withFiles("pcc_changing");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    private Board withFiles(String code) {
        var board = boardRepository.save(new Board(openGroup(code + "_g", code + " 그룹"), code, new BoardSettings(code, null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(true, 2, 100, "", true, ImagePosition.TOP, 800, false))));
        allowCollection(board, true);
        return board;
    }

    private long withPicture(HttpClient writer, Board board, String title) throws Exception {
        var path = "/boards/" + board.getCode() + "/write";
        long id = postId(submitMultipart(writer, path, path, fields(title, title + " 본문", false),
                List.of(new Part("files", "p.png", "image/png", png(900, 600)))));
        put(writer, board, id);
        return id;
    }

    private HttpResponse<String> visit(HttpClient client, String path, String etag) throws Exception {
        var request = htmlRequest(path).GET();
        if (etag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, etag);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aPageSeenAgainReadsNoTextAndIsNotSentAgain() throws Exception {
        var writer = member("pcc-writer");
        withPicture(writer, board, "둘째 사진 글");
        withPicture(writer, board, "첫 사진 글");
        open(writer, true);
        var address = address("pcc-writer");
        var first = visit(browser(), address, null);
        assertThat(first.body()).contains("첫 사진 글", "/image?size=small");
        // A small picture is answered once it is made: its making, still going on, would write to the files' rows.
        for (var picture : PICTURE.matcher(first.body()).results().map(found -> found.group(1)).toList()) {
            assertThat(get(browser(), picture).statusCode()).as(picture).isEqualTo(200);
        }

        var again = SqlLog.during(() -> page(browser(), address));
        assertThat(again).noneMatch(sql -> sql.contains("article_attachments") || sql.matches(".*\\.content(_doc)?\\b.*")
                || sql.contains("post_collection_visit_stats"));

        for (var path : List.of(address, address + "/" + withPicture(writer, board, "여는 글"))) {
            var etag = visit(browser(), path, null).headers().firstValue(HttpHeaders.ETAG).orElseThrow();
            var unchanged = visit(browser(), path, etag);
            assertThat(unchanged.statusCode()).as(path).isEqualTo(304);
            assertThat(unchanged.body()).isEmpty();
        }
        assertThat(visit(member("pcc-reader"), address, null).headers().firstValue(HttpHeaders.CACHE_CONTROL))
                .as("a member's page is their own").hasValueSatisfying(value -> assertThat(value).contains("no-store"));
    }

    @Test
    void everyChangeShowsOnTheNextPage() throws Exception {
        var writer = member("pcc-changer");
        long edited = withPicture(writer, changing, "고칠 글");
        long deleted = withPicture(writer, changing, "지울 글");
        open(writer, true);
        var address = address("pcc-changer");
        var etag = visit(browser(), address, null).headers().firstValue(HttpHeaders.ETAG).orElseThrow();
        var file = jdbcTemplate.queryForObject("SELECT id FROM article_attachments WHERE article_id = ?", Long.class, edited);

        // The files alone, then the text.
        var fields = new LinkedHashMap<String, Object>(fields("고칠 글", "고칠 글 본문", false));
        fields.put("removeFiles", List.of(file));
        submitMultipart(writer, post(changing, edited) + "/edit", post(changing, edited) + "/edit", fields, List.of());
        assertThat(page(browser(), address)).doesNotContain("/files/" + file + "/").contains("고칠 글 본문");
        submitMultipart(writer, post(changing, edited) + "/edit", post(changing, edited) + "/edit", fields("고친 글", "새 본문", false),
                List.of());
        assertThat(page(browser(), address)).contains("고친 글", "새 본문").doesNotContain("고칠 글 본문");

        submitForm(writer, post(changing, deleted), post(changing, deleted) + "/delete", Map.of());
        var changed = visit(browser(), address, etag);
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(changed.body()).doesNotContain("지울 글");
        assertThat(visit(browser(), address + "/" + deleted, null).statusCode()).isEqualTo(404);

        // Nobody reads the board any more.
        transactions.executeWithoutResult(status ->
                rules.deleteByResource("BOARD_GROUP", String.valueOf(changing.getGroup().getId())));
        assertThat(visit(browser(), address, null).body()).doesNotContain("고친 글", "새 본문");
        assertThat(visit(browser(), address + "/" + edited, null).statusCode()).isEqualTo(404);

        open(writer, false);
        assertThat(visit(browser(), address, etag).statusCode()).as("closed").isEqualTo(404);
    }
}
