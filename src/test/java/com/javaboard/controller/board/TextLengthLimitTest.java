package com.javaboard.controller.board;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.board.Board;
import com.javaboard.service.board.comment.CommentContentLimit;
import com.javaboard.service.message.MessageContentLimit;
import com.javaboard.service.settings.TextLengthLimit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comments (comment.max_length, default 2,000) and messages (message.max_length, default 5,000) are held to their site
 * settings on the web and in the app, a line break counting as one character like the page's counter, and the forms
 * show "0 / max자" under the box. Usernames start with "tl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TextLengthLimitTest extends BoardWebTest {

    @org.springframework.beans.factory.annotation.Autowired private SettingCache settingCache;

    @org.springframework.beans.factory.annotation.Autowired
    private List<TextLengthLimit> limits;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("tl-writer", "길이댓글", "tl-reader", "길이받는이"));
        board = board(openGroup("tl_group", "길이 그룹"), "tl_board", "길이 게시판", true);
    }

    @AfterEach
    void restore() {
        set(CommentContentLimit.KEY, CommentContentLimit.DEFAULT);
        set(MessageContentLimit.KEY, MessageContentLimit.DEFAULT);
    }

    private void set(String key, int value) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                String.valueOf(value), key)).isEqualTo(1);
        settingCache.onSaved(new com.javaboard.service.settings.SiteSettingChangedEvent(key));
    }

    @Test
    void aLineBreakIsOneCharacter() {
        assertThat(TextLengthLimit.count("가\r\n나\n다")).isEqualTo(5);
        assertThat(TextLengthLimit.count(null)).isZero();
    }

    @Test
    void commentsFollowTheSettingOnTheWebAndInTheApp() throws Exception {
        var writer = member("tl-writer");
        long article = write(writer, board, "댓글 길이 글", "본문");
        var post = "/boards/" + board.getCode() + "/" + article;
        assertThat(page(writer, post)).contains("char-count", "data-char-limit=\"2000\"", "> / <span>2,000</span>자")
                .doesNotContain("maxlength=\"2000\"");

        set(CommentContentLimit.KEY, 100);
        assertThat(page(writer, post)).contains("data-char-limit=\"100\"", "<span>100</span>자");
        var tooLong = submitForm(writer, post, post + "/comments", Map.of("content", "가".repeat(101)));
        assertThat(page(writer, location(tooLong))).contains("댓글은 100자 이하로 입력하세요. 지금 101자입니다.");
        // 50 lines of one character: 99 characters as the page counts them, 148 with the browser's \r\n.
        var lines = String.join("\r\n", java.util.Collections.nCopies(50, "가"));
        assertThat(location(submitForm(writer, post, post + "/comments", Map.of("content", lines)))).contains("#comment-");

        var token = appToken("tl-writer", PASSWORD);
        var app = appCall("POST", "/api/v1/boards/" + board.getCode() + "/articles/" + article + "/comments", token,
                "{\"content\":\"" + "나".repeat(101) + "\"}");
        assertThat(app.statusCode()).isEqualTo(400);
        assertThat(app.body()).contains("댓글은 100자 이하로 입력하세요.");
        assertThat(appCall("POST", "/api/v1/boards/" + board.getCode() + "/articles/" + article + "/comments", token,
                "{\"content\":\"" + "나".repeat(100) + "\"}").statusCode()).isEqualTo(201);
    }

    @Test
    void messagesFollowTheSetting() throws Exception {
        var writer = member("tl-writer");
        assertThat(page(writer, "/messages/write")).contains("data-char-limit=\"5000\"", "최대 5,000자");
        set(MessageContentLimit.KEY, 100);
        assertThat(page(writer, "/messages/write")).contains("data-char-limit=\"100\"", "최대 100자");
        var fields = new LinkedHashMap<String, Object>();
        fields.put("recipients", List.of("길이받는이"));
        fields.put("title", "긴 쪽지");
        fields.put("content", "다".repeat(101));
        assertThat(submitForm(writer, "/messages/write", "/messages/write", fields).body())
                .contains("내용은 100자 이하로 입력하세요. 지금 101자입니다.");
        fields.put("content", "다".repeat(100));
        assertThat(submitForm(writer, "/messages/write", "/messages/write", fields).statusCode()).isEqualTo(302);
    }

    @Test
    void thePostFormCountsToo() throws Exception {
        assertThat(page(member("tl-writer"), "/boards/" + board.getCode() + "/write"))
                .contains("data-char-count-for=\"article-body\"", "data-char-limit=\"20000\"", "/site-ui/char-count");
    }
}
