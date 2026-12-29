package com.javaboard.controller.linksummary;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.support.FakeShops;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Posts and comments, on the web and in the app, are stored without advertising marks and affiliate links in their
 * addresses. Usernames start with "corelink-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CoreAddressWebTest extends BoardWebTest {

    private static final FakeShops SHOPS = new FakeShops();
    private static final String WRITTEN = "https://link.coupang.com/a/product 과 https://news.example.com/a?id=1&utm_source=kakao&fbclid=x";
    private static final String STORED = FakeShops.PRODUCT + " 과 https://news.example.com/a?id=1";

    private Board text;
    private Board rich;

    @DynamicPropertySource
    static void shops(DynamicPropertyRegistry registry) {
        registry.add("javaboard.links.shop-site", SHOPS::site);
    }

    @AfterAll
    void stop() {
        SHOPS.close();
    }

    @BeforeAll
    void seed() {
        members(Map.of("corelink-writer", "꼬리떼기"));
        var group = openGroup("corelink_group", "꼬리 그룹");
        text = board(group, "corelink_text", "꼬리 글자", true);
        rich = board(group, "corelink_rich", "꼬리 편집기", true);
        grantDefaults("BOARD", text.getId());
        grantDefaults("BOARD", rich.getId());
        jdbcTemplate.update("UPDATE boards SET content_editor = 'RICH' WHERE id = ?", rich.getId());
    }

    private String stored(String column, long id) {
        return jdbcTemplate.queryForObject("SELECT " + column + " FROM articles WHERE id = ?", String.class, id);
    }

    @Test
    void aPostAndItsCommentOnTheWeb() throws Exception {
        var writer = member("corelink-writer");
        long id = write(writer, text, "꼬리 붙은 글", WRITTEN);
        assertThat(stored("content", id)).isEqualTo(STORED);
        var post = "/boards/corelink_text/" + id;
        submitForm(writer, post + "/edit", post + "/edit", fields("고친 글", "고침 " + WRITTEN, false));
        assertThat(stored("content", id)).isEqualTo("고침 " + STORED);
        assertThat(lastAudit("ARTICLE_LINK_CHANGE")).containsEntry("TARGET_ID", String.valueOf(id)).extractingByKey("DETAIL").asString()
                .contains("username=corelink-writer, board=corelink_text, links=2", "https://link.coupang.com/a/product → " + FakeShops.PRODUCT,
                        "https://news.example.com/a?id=1&utm_source=kakao&fbclid=x → https://news.example.com/a?id=1");
        submitMultipart(writer, post, post + "/comments", Map.of("content", WRITTEN), List.of());
        assertThat(jdbcTemplate.queryForObject("SELECT content FROM article_comments WHERE article_id = ?", String.class, id)).isEqualTo(STORED);
        assertThat(lastAudit("COMMENT_LINK_CHANGE").get("DETAIL").toString()).contains("links=2", " → " + FakeShops.PRODUCT);
    }

    /** What a secret post links to is not told to those who read the logs. */
    @Test
    void aSecretPostsAddressesAreNotLogged() throws Exception {
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", text.getId());
        var fields = fields("비밀 링크", WRITTEN, false);
        fields.put("secret", "true");
        long id = postId(submitForm(member("corelink-writer"), "/boards/corelink_text/write", "/boards/corelink_text/write", fields));
        assertThat(stored("content", id)).isEqualTo(STORED);
        assertThat(lastAudit("ARTICLE_LINK_CHANGE")).containsEntry("TARGET_ID", String.valueOf(id)).extractingByKey("DETAIL").asString()
                .contains("links=2").doesNotContain("http");
    }

    @Test
    void inTheApp() throws Exception {
        var token = appToken("corelink-writer", PASSWORD);
        var sent = appCall("POST", "/api/v1/boards/corelink_text/articles", token, "{\"title\":\"앱의 글\",\"content\":\"" + WRITTEN + "\"}");
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
        assertThat(jdbcTemplate.queryForObject("SELECT content FROM articles WHERE title = '앱의 글'", String.class)).isEqualTo(STORED);
    }

    /** An address hidden behind words, and one in code, which stays as written. */
    @Test
    void inTheEditor() throws Exception {
        var fields = fields("편집기 글", "글자", false);
        fields.put("contentDoc", """
                {"type":"doc","content":[
                {"type":"paragraph","content":[{"type":"text","text":"상품","marks":[{"type":"link","attrs":{"href":"https://link.coupang.com/a/product"}}]},
                {"type":"text","text":" https://news.example.com/b?gclid=1"}]},
                {"type":"codeBlock","content":[{"type":"text","text":"curl https://api.example.com/?utm_source=x"}]}]}""");
        var path = "/boards/corelink_rich/write";
        long id = postId(submitForm(member("corelink-writer"), path, path, fields));
        assertThat(stored("content_doc", id)).contains("\"" + FakeShops.PRODUCT + "\"", " https://news.example.com/b\"", "?utm_source=x")
                .doesNotContain("link.coupang.com");
        assertThat(lastAudit("ARTICLE_LINK_CHANGE").get("DETAIL").toString()).contains("https://link.coupang.com/a/product → ");
        assertThat(stored("content", id)).contains("https://news.example.com/b\n").doesNotContain("gclid");
    }
}
