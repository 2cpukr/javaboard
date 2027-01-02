package com.javaboard.service.boardtext;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A board's write template and post notice (V45): administrators set them (`/api/admin/boards/{id}/write-texts`,
 * audited without the texts); a new post's text box starts with the template and a template sent untouched is
 * refused (replies too are left alone); the notice is shown above or under posts and over the form they are written in,
 * with links, never stored in them. Either may be written in the web editor (V223): its look is shown where the page can,
 * its words everywhere else.
 * Usernames start with "bwt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardWriteTextTest extends BoardWebTest {

    private static final String ADMIN = "bwt-admin";
    private static final String TEMPLATE = "■ 상품명:\n■ 가격:";

    private Board market;
    private Board repairs;

    @BeforeAll
    void seed() {
        members(Map.of("bwt-writer", "양식작성자"));
        menuAdmin(ADMIN, PASSWORD);
        BoardGroup group = openGroup("bwt_group", "양식 그룹");
        market = board(group, "bwt_market", "장터", true);
        grantDefaults("BOARD", market.getId());
        repairs = boardRepository.save(new Board(group, "bwt_repairs", new BoardSettings("수리", null, 20,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false, BoardAttachments.OFF,
                new BoardEditor(ContentFormat.RICH))));
        grantDefaults("BOARD", repairs.getId());
    }

    private HttpResponse<String> texts(String method, String body) throws Exception {
        return sendJson(method, "/api/admin/boards/" + market.getId() + "/write-texts", ADMIN, PASSWORD, body);
    }

    private void save(boolean templateOn, String position) throws Exception {
        var saved = texts("PUT", "{\"template\":\"■ 상품명:\\r\\n■ 가격:  \",\"templateEnabled\":" + templateOn
                + ",\"notice\":\"거래 전 판매자 정보를 확인하세요. 안내: https://example.com/guide.\",\"noticePosition\":\""
                + position + "\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    }

    @Test
    void administratorsSetTheTemplateAndNotice() throws Exception {
        var found = texts("GET", "");
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(found.body()).contains("\"templateEnabled\":false", "\"noticePosition\":\"NONE\"");

        var noTemplate = texts("PUT", "{\"template\":\"  \",\"templateEnabled\":true,\"notice\":\"\",\"noticePosition\":\"NONE\"}");
        assertThat(noTemplate.statusCode()).isEqualTo(400);
        assertThat(noTemplate.body()).contains("글쓰기 양식을 입력하세요.");
        assertThat(texts("PUT", "{\"template\":\"\",\"templateEnabled\":false,\"notice\":\"\",\"noticePosition\":\"TOP\"}")
                .statusCode()).isEqualTo(400);
        assertThat(texts("PUT", "{\"template\":\"\",\"templateEnabled\":false,\"notice\":\"\",\"noticePosition\":\"SIDE\"}")
                .statusCode()).isEqualTo(400);
        assertThat(texts("PUT", "{\"template\":\"" + "가".repeat(5001) + "\",\"templateEnabled\":true,\"notice\":\"\",\"noticePosition\":\"NONE\"}")
                .statusCode()).isEqualTo(400);

        save(true, "BOTH");
        var stored = jdbcTemplate.queryForMap("SELECT write_template, write_template_enabled, post_notice_position FROM boards WHERE id = ?",
                market.getId());
        assertThat(stored).containsEntry("WRITE_TEMPLATE", TEMPLATE).containsEntry("WRITE_TEMPLATE_ENABLED", true)
                .containsEntry("POST_NOTICE_POSITION", "BOTH");
        assertThat(lastAudit("BOARD_WRITE_TEXTS_UPDATE")).containsEntry("TARGET_ID", String.valueOf(market.getId()))
                .extractingByKey("DETAIL").asString()
                .endsWith("template=on, templateLength=" + TEMPLATE.length() + ", notice=BOTH, noticeLength=50")
                .doesNotContain("상품명", "판매자");

        assertThat(page(adminClient(), "/admin/boards")).contains("edit-write-texts", "id=\"write-texts-dialog\"",
                "/admin/boards-ui/board-write-texts");
    }

    private HttpClient adminClient() throws Exception {
        var client = browser();
        login(client, ADMIN, PASSWORD);
        return client;
    }

    @Test
    void aNewPostStartsWithTheTemplateAndMustFillIt() throws Exception {
        save(true, "NONE");
        var writer = member("bwt-writer");
        var path = "/boards/bwt_market/write";
        assertThat(page(writer, path)).contains("■ 상품명:\n■ 가격:</textarea>");

        var untouched = submitForm(writer, path, path, fields("팝니다", "■ 상품명: \n\n■ 가격:", false));
        assertThat(untouched.statusCode()).isEqualTo(200);
        assertThat(untouched.body()).contains("content-error", "양식의 빈 곳을 채워 주세요.");

        long id = write(writer, market, "팝니다", "■ 상품명: 자전거\n■ 가격: 5만원");
        var reply = "/boards/bwt_market/" + id + "/reply";
        assertThat(page(writer, reply)).as("the text box is empty; the post's own words are only on the quote button")
                .containsPattern("<textarea id=\"article-body\"[^>]*></textarea>");
        assertThat(location(submitForm(writer, reply, reply, fields("Re: 팝니다", TEMPLATE, false)))).startsWith("/boards/bwt_market/");

        save(false, "NONE");
        assertThat(page(writer, path)).doesNotContain("■ 상품명:");
        write(writer, market, "양식 끔", TEMPLATE);
    }

    @Test
    void theNoticeIsShownWhereChosenWithLinksAndNotStored() throws Exception {
        var writer = member("bwt-writer");
        save(false, "TOP");
        long id = write(writer, market, "공지 확인", "본문입니다");
        var post = page(writer, "/boards/bwt_market/" + id);
        assertThat(post).contains("post-notice-top", "거래 전 판매자 정보를 확인하세요.",
                "href=\"https://example.com/guide\"", "rel=\"nofollow ugc noopener noreferrer\"").doesNotContain("post-notice-bottom");
        assertThat(post.indexOf("post-notice-top")).isLessThan(post.indexOf("본문입니다", post.indexOf("article-content")));
        assertThat(jdbcTemplate.queryForObject("SELECT content FROM articles WHERE id = ?", String.class, id)).isEqualTo("본문입니다");
        assertTheFormsShowTheNotice(writer, id);

        save(false, "BOTTOM");
        post = page(writer, "/boards/bwt_market/" + id);
        assertThat(post).contains("post-notice-bottom").doesNotContain("post-notice-top");
        assertThat(post.indexOf("post-notice-bottom")).isGreaterThan(post.indexOf("본문입니다", post.indexOf("article-content")));
        assertTheFormsShowTheNotice(writer, id);

        save(false, "NONE");
        assertThat(page(writer, "/boards/bwt_market/" + id)).doesNotContain("post-notice");
        for (var form : forms(id)) {
            assertThat(page(writer, form)).as(form).doesNotContain("post-notice");
        }
    }

    /** Wherever the notice stands beside posts, a new post, a reply and an edit have it once, over the title. */
    private void assertTheFormsShowTheNotice(HttpClient writer, long id) throws Exception {
        for (var form : forms(id)) {
            assertThat(page(writer, form)).as(form).containsOnlyOnce("post-notice-form")
                    .doesNotContain("post-notice-top", "post-notice-bottom")
                    .satisfies(inOrder("post-notice-form", "거래 전 판매자 정보를 확인하세요.", "href=\"https://example.com/guide\"",
                            "id=\"title\"", "id=\"article-body\""));
        }
    }

    private static List<String> forms(long id) {
        return List.of("/boards/bwt_market/write", "/boards/bwt_market/" + id + "/reply", "/boards/bwt_market/" + id + "/edit");
    }

    @Test
    void theNoticeTextIsNeverMarkup() throws Exception {
        var saved = texts("PUT", "{\"template\":\"\",\"templateEnabled\":false,\"notice\":\"<script>x</script> javascript:alert(1) http://a.example/<b>\",\"noticePosition\":\"TOP\"}");
        assertThat(saved.statusCode()).isEqualTo(200);
        long id = write(member("bwt-writer"), market, "표시", "내용");
        for (var page : List.of(page(browser(), "/boards/bwt_market/" + id), page(member("bwt-writer"), "/boards/bwt_market/write"))) {
            assertThat(page).contains("&lt;script&gt;x&lt;/script&gt;", "href=\"http://a.example/\"")
                    .doesNotContain("<script>x", "href=\"javascript");
        }
        save(false, "NONE");
    }

    private static final String TABLE = "{\"type\":\"table\",\"content\":[{\"type\":\"tableRow\",\"content\":["
            + "{\"type\":\"tableHeader\",\"content\":[" + paragraph("모델명") + "]},"
            + "{\"type\":\"tableCell\",\"content\":[%s]}]}]}";

    private static String paragraph(String text) {
        return "{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"" + text + "\"}]}";
    }

    private static String doc(String... nodes) {
        return "{\"type\":\"doc\",\"content\":[" + String.join(",", nodes) + "]}";
    }

    private HttpResponse<String> saveDocs(Board board, String templateDoc, String noticeDoc) throws Exception {
        var body = new LinkedHashMap<String, Object>();
        body.put("template", "보낸 글자는 쓰지 않음");
        body.put("templateDoc", templateDoc);
        body.put("templateEnabled", templateDoc != null);
        body.put("noticeDoc", noticeDoc);
        body.put("noticePosition", noticeDoc == null ? "NONE" : "TOP");
        return sendJson("PUT", "/api/admin/boards/" + board.getId() + "/write-texts", ADMIN, PASSWORD,
                new ObjectMapper().writeValueAsString(body));
    }

    @Test
    void aTemplateWrittenInTheEditorStartsThePostWithItsTable() throws Exception {
        var empty = doc(TABLE.formatted("{\"type\":\"paragraph\"}"));
        var saved = saveDocs(repairs, empty, null);
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(saved.body(), "$.template")).as("its own words, not those sent").isEqualTo("모델명");
        var writer = member("bwt-writer");
        var path = "/boards/bwt_repairs/write";
        assertThat(page(writer, path)).contains("tableHeader").contains("모델명</textarea>");

        var fields = fields("고장", "글자", false);
        fields.put("contentDoc", empty);
        assertThat(submitForm(writer, path, path, fields).body()).contains("양식의 빈 곳을 채워 주세요.");
        fields.put("contentDoc", doc(TABLE.formatted(paragraph("X11"))));
        var id = postId(submitForm(writer, path, path, fields));
        assertThat(page(writer, "/boards/bwt_repairs/" + id)).contains("<th", "모델명", "X11");
        assertThat(page(writer, "/boards/bwt_repairs/" + id + "/reply")).as("a reply does not start with it").doesNotContain("모델명</textarea>");

        // Back to plain text: nothing of the document is left.
        sendJson("PUT", "/api/admin/boards/" + repairs.getId() + "/write-texts", ADMIN, PASSWORD,
                "{\"template\":\"■ 모델명:\",\"templateEnabled\":true,\"notice\":\"\",\"noticePosition\":\"NONE\"}");
        assertThat(boardRepository.findById(repairs.getId()).orElseThrow().getWriteTemplateDoc()).isNull();
        assertThat(page(writer, path)).contains("■ 모델명:</textarea>").doesNotContain("tableHeader");
    }

    @Test
    void aBoardOfPlainTextTakesTheWordsOfSuchATemplate() throws Exception {
        assertThat(saveDocs(market, doc(paragraph("모델명:"), paragraph("증상:")), null).statusCode()).isEqualTo(200);
        var writer = member("bwt-writer");
        var path = "/boards/bwt_market/write";
        assertThat(page(writer, path)).containsPattern("모델명:\\n+증상:</textarea>").doesNotContain("paragraph");
        assertThat(submitForm(writer, path, path, fields("그대로", "모델명:\n증상:", false)).body()).contains("양식의 빈 곳을 채워 주세요.");
        write(writer, market, "채움", "모델명: X11\n증상: 안 켜짐");
        save(false, "NONE");
    }

    @Test
    void aNoticeWrittenInTheEditorIsShownAsWrittenOverPostsAndForms() throws Exception {
        var bold = "{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"먼저 <script>x</script> 읽기\",\"marks\":[{\"type\":\"bold\"}]}]}";
        assertThat(saveDocs(market, null, doc(bold)).statusCode()).isEqualTo(200);
        var writer = member("bwt-writer");
        long id = write(writer, market, "꾸민 안내", "본문");
        for (var page : List.of(page(browser(), "/boards/bwt_market/" + id), page(writer, "/boards/bwt_market/write"))) {
            assertThat(page).contains("<strong>먼저 &lt;script&gt;x&lt;/script&gt; 읽기</strong>").doesNotContain("<script>x");
        }
        save(false, "NONE");
    }

    @Test
    void whatTheEditorMayNotHoldIsRefusedAtItsField() throws Exception {
        var picture = saveDocs(repairs, null, doc("{\"type\":\"image\",\"attrs\":{\"id\":1}}"));
        assertThat(picture.statusCode()).isEqualTo(400);
        assertThat(picture.body()).contains("안내문에는 이미지를 넣을 수 없습니다.");
        var tooLong = saveDocs(repairs, doc(paragraph("가".repeat(5001))), null);
        assertThat(tooLong.statusCode()).isEqualTo(400);
        assertThat(tooLong.body()).contains("글쓰기 양식은 5000자 이하로 입력하세요.");
        assertThat(saveDocs(repairs, "{\"type\":\"doc\"", null).statusCode()).isEqualTo(400);
        var blank = saveDocs(repairs, doc("{\"type\":\"paragraph\"}"), null);
        assertThat(blank.statusCode()).as("switched on with nothing in it").isEqualTo(400);
        assertThat(blank.body()).contains("글쓰기 양식을 입력하세요.");
    }
}
