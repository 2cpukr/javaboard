package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.MinimumLengths;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The fewest characters of a post's title and text and of a comment (site settings, 5 each on a new site; tests start
 * at 0 and this class sets them), counting only what shows. Usernames start with "min-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MinimumLengthTest extends BoardWebTest {

    @Autowired
    private SettingCache settingCache;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("min-writer", "최소글쓴이"));
        board = board(openGroup("min_group", "최소 그룹"), "min_free", "최소 자유", true);
    }

    @BeforeEach
    void minimums() {
        for (var kind : MinimumLengths.Kind.values()) {
            set(kind.key(), "5");
        }
    }

    @AfterEach
    void none() {
        for (var kind : MinimumLengths.Kind.values()) {
            set(kind.key(), "0");
        }
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
    }

    @Test
    void shortTitlesTextsAndCommentsAreSentBackCountingOnlyWhatShows() throws Exception {
        var writer = member("min-writer");
        var write = "/boards/min_free/write";
        var refused = submitForm(writer, write, write, fields("짧은 글", "가 나 다\u3000라\n", false));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("제목은 5자 이상 입력하세요.", "내용은 5자 이상 입력하세요.");

        long article = write(writer, board, "다섯 글자 제목", "가나다라마");
        var view = "/boards/min_free/" + article;
        var shortComment = submitForm(writer, view, view + "/comments", Map.of("content", "좋아요 ㅋ"));
        assertThat(location(shortComment)).endsWith("#comment-form");
        assertThat(page(writer, view)).contains("댓글은 5자 이상 입력하세요.");
        assertThat(location(submitForm(writer, view, view + "/comments", Map.of("content", "좋아요 ㅋㅋ")))).contains("?c=");

        set(MinimumLengths.Kind.COMMENT.key(), "0");
        assertThat(location(submitForm(writer, view, view + "/comments", Map.of("content", "ㅋ")))).contains("?c=");
    }

    @Test
    void theFormsTellTheMinimumBeforeAnythingIsSent() throws Exception {
        var writer = member("min-writer");
        long article = write(writer, board, "미리 알리는 글", "가나다라마");
        assertThat(page(writer, "/boards/min_free/write")).doesNotContain(">5자 이상 입력하세요.</p>").contains("5자 이상, 최대 ",
                "data-min-length-for=\"#title\" data-min-length=\"5\" data-too-short=\"제목은 5자 이상 입력하세요.\"",
                "data-min-length-for=\"#article-body\" data-min-length=\"5\"");
        assertThat(page(writer, "/boards/min_free/" + article)).contains("댓글을 입력하세요 (5자 이상)",
                "data-too-short=\"댓글은 5자 이상 입력하세요.\"");

        none();
        assertThat(page(writer, "/boards/min_free/write")).doesNotContain("자 이상");
        assertThat(page(writer, "/boards/min_free/" + article)).contains("placeholder=\"댓글을 입력하세요\"");
    }

    @Test
    void visibleCharactersAreCountedOneEach() {
        assertThat(MinimumLengths.visibleCount("가 나\n다\u3000\u200B라")).isEqualTo(4);
        assertThat(MinimumLengths.visibleCount("\uD83D\uDC4D!")).isEqualTo(2);
        assertThat(MinimumLengths.visibleCount(null)).isZero();
    }
}
