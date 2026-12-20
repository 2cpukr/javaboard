package com.javaboard.controller.board;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.service.board.ArticleContentLimit;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A post's text is held to the site setting article.max_content_length (default 20,000 characters, about 200 lines)
 * on the web, in the app and for text made from a web editor document; the write form tells the limit. Usernames start
 * with "cl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ArticleContentLimitTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private ArticleContentLimit limit;

    private Board text;
    private Board rich;

    @BeforeAll
    void seed() {
        members(Map.of("cl-writer", "길이쓴이"));
        var group = openGroup("cl_group", "길이 그룹");
        text = board(group, "cl_text", BoardEditor.TEXT);
        rich = board(group, "cl_rich", new BoardEditor(ContentFormat.RICH, 1));
    }

    private Board board(com.javaboard.domain.board.BoardGroup group, String code, BoardEditor editor) {
        return boardRepository.save(new Board(group, code, new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT,
                0, true, BoardVoting.OFF, false, false, BoardAttachments.OFF, editor)));
    }

    @AfterEach
    void restore() {
        setLimit(ArticleContentLimit.DEFAULT);
    }

    private void setLimit(int value) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                String.valueOf(value), ArticleContentLimit.KEY)).isEqualTo(1);
        settingCache.onSaved(new SiteSettingChangedEvent(ArticleContentLimit.KEY));
    }

    @Test
    void theDefaultIsAbout200LinesAndTheFormSaysSo() throws Exception {
        assertThat(limit.maxLength()).isEqualTo(20_000);
        assertThat(limit.lines()).isEqualTo(200);
        assertThat(page(member("cl-writer"), "/boards/cl_text/write")).contains("최대 20,000자(약 200줄)");
    }

    @Test
    void textPastTheLimitIsRefusedOnTheWebAndInTheApp() throws Exception {
        setLimit(1_000);
        var writer = member("cl-writer");
        var path = "/boards/cl_text/write";
        var tooLong = submitForm(writer, path, path, fields("긴 글", "가".repeat(1_001), false));
        assertThat(tooLong.statusCode()).isEqualTo(200);
        assertThat(tooLong.body()).contains("내용은 1,000자(약 10줄) 이하로 입력하세요. 지금 1,001자입니다.");
        assertThat(write(writer, text, "딱 맞는 글", "가".repeat(1_000))).isPositive();

        var token = appToken("cl-writer", PASSWORD);
        var app = appCall("POST", "/api/v1/boards/cl_text/articles", token,
                "{\"title\":\"앱 긴 글\",\"content\":\"" + "나".repeat(1_001) + "\"}");
        assertThat(app.statusCode()).isEqualTo(400);
        assertThat(app.body()).contains("내용은 1,000자(약 10줄) 이하로 입력하세요.");

        setLimit(2_000);
        assertThat(write(writer, text, "늘린 한도", "가".repeat(1_001))).isPositive();
    }

    @Test
    void theTextOfAnEditorDocumentCountsAndItsFormattingHasRoom() throws Exception {
        setLimit(1_000);
        var writer = member("cl-writer");
        var path = "/boards/cl_rich/write";
        var fields = fields("편집기 긴 글", "짧게", false);
        fields.put("contentDoc", "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\","
                + "\"text\":\"" + "다".repeat(1_001) + "\"}]}]}");
        var refused = submitForm(writer, path, path, fields);
        assertThat(refused.statusCode()).isNotEqualTo(302);
        assertThat(refused.body()).contains("1,000자(약 10줄)");

        var bold = "{\"type\":\"text\",\"marks\":[{\"type\":\"bold\"}],\"text\":\"라\"}";
        var many = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            many.append(i == 0 ? "" : ",").append(bold);
        }
        fields.put("contentDoc", "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[" + many + "]}]}");
        assertThat(location(submitForm(writer, path, path, fields))).as("about 13,000 characters of JSON for 250 of text")
                .startsWith("/boards/cl_rich/");
    }
}
