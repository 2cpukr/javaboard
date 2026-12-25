package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import com.javaboard.service.message.MessageBlockService;
import com.javaboard.service.notification.NotificationQueryService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Blocking a member (the message block list): the blocker sees the blocked member named "차단한 회원" in lists and
 * on the home page, and their posts' and comments' text covered, on the web and in the app, in notifications (pushes
 * too) and site search as well; others see everything.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberBlockTest extends BoardWebTest {

    @Autowired
    private MessageBlockService blocks;

    @Autowired
    private NotificationQueryService notifications;

    private Board board;
    private Board lines;

    @BeforeAll
    void seed() {
        members(Map.of("blk-blocker", "막는이", "blk-blocked", "막힌이", "blk-other", "보는이",
                "blk-told", "알림받는이", "blk-teller", "말거는이"));
        var group = openGroup("blk_group", "차단 그룹");
        board = board(group, "blk_free", "차단 자유", true);
        lines = board(group, "blk_line", "차단 한줄", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", OneLineBoardSkin.ID, lines.getId());
    }

    private String searched(HttpClient client, String words) throws Exception {
        return page(client, "/search?q=" + URLEncoder.encode(words, StandardCharsets.UTF_8));
    }

    @Test
    void notificationsAndSearchCoverWhatTheBlockedMemberWroteToo() throws Exception {
        var told = member("blk-told");
        var teller = member("blk-teller");
        long id = write(told, board, "알림받는이의 글", "내 글 본문입니다");
        var path = "/boards/blk_free/" + id;
        submitForm(teller, path, path + "/comments", Map.of("content", "가려져야 하는 댓글"));
        write(teller, board, "말건사람의 새 글", "숨은조각 심한 말입니다");
        submitForm(teller, "/boards/blk_line", "/boards/blk_line/lines", Map.of("text", "숨은조각 한 줄입니다"));
        var notification = jdbcTemplate.queryForObject("SELECT n.id FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = 'blk-told'", Long.class);
        var token = appToken("blk-told", PASSWORD);

        assertThat(page(told, "/notifications")).as("before blocking").contains("말거는이", "가려져야 하는 댓글");
        assertThat(searched(told, "숨은조각")).contains("심한 말입니다", "한 줄입니다");

        blocks.block(Long.valueOf(userId("blk-told")), "말거는이");

        assertThat(page(told, "/notifications")).contains("차단한 회원", "차단한 회원의 댓글입니다.", "알림받는이의 글")
                .doesNotContain("말거는이", "가려져야 하는 댓글");
        assertThat(appCall("GET", "/api/v1/notifications", token, null).body())
                .contains("\"actor\":\"차단한 회원\"", "차단한 회원의 댓글입니다.").doesNotContain("말거는이", "가려져야 하는 댓글");
        assertThat(notifications.push(notification).orElseThrow().text()).as("the push")
                .isEqualTo("차단한 회원 님이 내 글에 댓글을 남겼습니다.: 알림받는이의 글");

        assertThat(searched(told, "숨은조각")).contains("말건사람의 새 글", "차단한 회원의 글입니다.")
                .doesNotContain("심한 말입니다", "한 줄입니다", "말거는이");
        var found = appCall("GET", "/api/v1/search?q=" + URLEncoder.encode("숨은조각", StandardCharsets.UTF_8), token, null);
        assertThat(found.body()).contains("\"author\":\"차단한 회원\"", "차단한 회원의 글입니다.")
                .doesNotContain("심한 말입니다", "한 줄입니다", "말거는이");
        assertThat(searched(member("blk-other"), "숨은조각")).as("others see it").contains("심한 말입니다", "말거는이");
    }

    @Test
    void theBlockerNoLongerSeesWhatTheBlockedMemberWrote() throws Exception {
        var blocked = member("blk-blocked");
        long id = write(blocked, board, "막힌이의 제목", "막힌이의 본문");
        var path = "/boards/blk_free/" + id;
        assertThat(location(submitForm(blocked, path, path + "/comments", Map.of("content", "막힌이의 댓글"))))
                .startsWith(path + "?c=");
        var key = jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = ?", String.class, "blk-blocked");

        var blocker = member("blk-blocker");
        assertThat(page(blocker, path)).as("before blocking").contains("막힌이의 본문", "막힌이의 댓글",
                "data-member-block=\"/members/" + key + "/block\"");
        assertThat(location(get(blocker, "/members/" + key + "/block")))
                .isEqualTo("/my/blocks?nickname=막힌이");
        assertThat(page(blocker, "/my/blocks?nickname=막힌이")).contains("value=\"막힌이\"");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "막힌이"))))
                .isEqualTo("/my/blocks?blocked");

        var view = page(blocker, path);
        assertThat(view).contains("막힌이의 제목", "차단한 회원의 글입니다.", "차단한 회원의 댓글입니다.", "차단한 회원",
                        "data-member-block=\"/my/blocks\"", "data-member-blocked=\"true\"")
                .doesNotContain("막힌이의 본문", "막힌이의 댓글", "data-member-name=\"막힌이\"", "data-member-message", "writer-mark");
        assertThat(page(blocker, "/boards/blk_free")).contains("막힌이의 제목", "차단한 회원").doesNotContain(">막힌이<");
        assertThat(page(blocker, "/search?q=" + URLEncoder.encode("막힌이의", StandardCharsets.UTF_8)))
                .as("site search").contains("title=\"차단한 회원\">차단한 회원</span>").doesNotContain(">막힌이<");
        assertThat(page(blocker, "/")).as("the home page's recent posts (a cache shared by everyone)")
                .contains("막힌이의 제목", "차단한 회원");
        assertThat(page(member("blk-other"), "/")).contains("막힌이의 제목", "막힌이").doesNotContain("차단한 회원");

        var other = member("blk-other");
        assertThat(page(other, path)).as("others see everything").contains("막힌이의 본문", "막힌이의 댓글", "writer-mark")
                .doesNotContain("차단한 회원");
        assertThat(page(browser(), path)).as("visitors too").contains("막힌이의 본문").doesNotContain("차단한 회원",
                "data-member-block");

        // The app follows the same rule.
        var token = appToken("blk-blocker", PASSWORD);
        var list = appCall("GET", "/api/v1/boards/blk_free/articles", token, null);
        assertThat(list.body()).contains("\"author\":\"차단한 회원\"").doesNotContain("\"author\":\"막힌이\"");
        for (var screen : List.of("/api/v1/home", "/api/v1/recent")) {
            assertThat(appCall("GET", screen, token, null).body()).as(screen).contains("막힌이의 제목", "\"author\":\"차단한 회원\"")
                    .doesNotContain("\"author\":\"막힌이\"");
        }
        var post = appCall("GET", "/api/v1/boards/blk_free/articles/" + id, token, null);
        assertThat(post.body()).contains("차단한 회원의 글입니다.", "차단한 회원의 댓글입니다.")
                .doesNotContain("막힌이의 본문", "막힌이의 댓글");
        var comments = appCall("GET", "/api/v1/boards/blk_free/articles/" + id + "/comments", token, null);
        assertThat(comments.body()).contains("차단한 회원의 댓글입니다.").doesNotContain("막힌이의 댓글");
        assertThat(appCall("GET", "/api/v1/boards/blk_free/articles/" + id, appToken("blk-other", PASSWORD), null).body())
                .contains("막힌이의 본문");

        // Unblocking shows it all again at once.
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks/" + key + "/delete", Map.of())))
                .isEqualTo("/my/blocks?unblocked");
        assertThat(page(blocker, path)).contains("막힌이의 본문", "막힌이의 댓글").doesNotContain("차단한 회원");
    }
}
