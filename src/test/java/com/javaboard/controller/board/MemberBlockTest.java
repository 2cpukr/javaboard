package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Blocking a member (the message block list): the blocker sees the blocked member named "차단한 회원" in lists and
 * on the home page, and their posts' and comments' text covered, on the web and in the app; others see everything.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberBlockTest extends BoardWebTest {

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("blk-blocker", "막는이", "blk-blocked", "막힌이", "blk-other", "보는이"));
        var group = openGroup("blk_group", "차단 그룹");
        board = board(group, "blk_free", "차단 자유", true);
    }

    @Test
    void theBlockerNoLongerSeesWhatTheBlockedMemberWrote() throws Exception {
        var blocked = member("blk-blocked");
        long id = write(blocked, board, "막힌이의 제목", "막힌이의 본문");
        var path = "/boards/blk_free/" + id;
        assertThat(location(submitForm(blocked, path, path + "/comments", Map.of("content", "막힌이의 댓글"))))
                .startsWith(path + "?comment=");
        var key = jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = ?", String.class, "blk-blocked");

        var blocker = member("blk-blocker");
        assertThat(page(blocker, path)).as("before blocking").contains("막힌이의 본문", "막힌이의 댓글",
                "data-member-block=\"/members/" + key + "/block\"");
        assertThat(location(get(blocker, "/members/" + key + "/block")))
                .isEqualTo("/messages/blocks?nickname=막힌이");
        assertThat(page(blocker, "/messages/blocks?nickname=막힌이")).contains("value=\"막힌이\"");
        assertThat(location(submitForm(blocker, "/messages/blocks", "/messages/blocks", Map.of("nickname", "막힌이"))))
                .isEqualTo("/messages/blocks?blocked");

        var view = page(blocker, path);
        assertThat(view).contains("막힌이의 제목", "차단한 회원의 글입니다.", "차단한 회원의 댓글입니다.", "차단한 회원",
                        "data-member-block=\"/messages/blocks\"", "data-member-blocked=\"true\"")
                .doesNotContain("막힌이의 본문", "막힌이의 댓글", "data-member-name=\"막힌이\"", "data-member-message");
        assertThat(page(blocker, "/boards/blk_free")).contains("막힌이의 제목", "차단한 회원").doesNotContain(">막힌이<");
        assertThat(page(blocker, "/search?q=" + URLEncoder.encode("막힌이의", StandardCharsets.UTF_8)))
                .as("site search").contains("class=\"article-author\">차단한 회원</span>");
        assertThat(page(blocker, "/")).as("the home page's recent posts (a cache shared by everyone)")
                .contains("막힌이의 제목", "차단한 회원");
        assertThat(page(member("blk-other"), "/")).contains("막힌이의 제목", "막힌이").doesNotContain("차단한 회원");

        var other = member("blk-other");
        assertThat(page(other, path)).as("others see everything").contains("막힌이의 본문", "막힌이의 댓글")
                .doesNotContain("차단한 회원");
        assertThat(page(browser(), path)).as("visitors too").contains("막힌이의 본문").doesNotContain("차단한 회원",
                "data-member-block");

        // The app follows the same rule.
        var token = appToken("blk-blocker", PASSWORD);
        var list = appCall("GET", "/api/v1/boards/blk_free/articles", token, null);
        assertThat(list.body()).contains("\"author\":\"차단한 회원\"").doesNotContain("\"author\":\"막힌이\"");
        var post = appCall("GET", "/api/v1/boards/blk_free/articles/" + id, token, null);
        assertThat(post.body()).contains("차단한 회원의 글입니다.", "차단한 회원의 댓글입니다.")
                .doesNotContain("막힌이의 본문", "막힌이의 댓글");
        var comments = appCall("GET", "/api/v1/boards/blk_free/articles/" + id + "/comments", token, null);
        assertThat(comments.body()).contains("차단한 회원의 댓글입니다.").doesNotContain("막힌이의 댓글");
        assertThat(appCall("GET", "/api/v1/boards/blk_free/articles/" + id, appToken("blk-other", PASSWORD), null).body())
                .contains("막힌이의 본문");

        // Unblocking shows it all again at once.
        assertThat(location(submitForm(blocker, "/messages/blocks", "/messages/blocks/" + key + "/delete", Map.of())))
                .isEqualTo("/messages/blocks?unblocked");
        assertThat(page(blocker, path)).contains("막힌이의 본문", "막힌이의 댓글").doesNotContain("차단한 회원");
    }
}
