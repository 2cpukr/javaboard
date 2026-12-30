package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 게시판 설정 "비밀글을 볼 수 있는 사람" and "댓글이 달리면 수정 막기" (a board for quotes): a post its author made secret stays
 * open to who commented on it, and one others answered is no longer edited but still made secret. Usernames start with "anp-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AnsweredPostTest extends BoardWebTest {

    private Board quotes;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("anp-asker", "묻는이", "anp-vendor", "파는업체", "anp-other", "다른이", "anp-manager", "견적지기"));
        var group = openGroup("anp_group", "견적 그룹");
        quotes = board(group, "anp_quotes", "견적 게시판", true);
        plain = board(group, "anp_plain", "보통 게시판", true);
        for (var board : List.of(quotes, plain)) {
            grantDefaults("BOARD", board.getId());
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("anp-manager"));
            jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", board.getId());
        }
        set(true, true);
    }

    private void set(boolean shared, boolean locked) {
        jdbcTemplate.update("UPDATE boards SET secret_posts_shared = ?, edit_lock_comments = ? WHERE id = ?", shared, locked ? 1 : 0, quotes.getId());
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private void comment(HttpClient client, Board board, long id, String text) throws Exception {
        location(submitForm(client, post(board, id), post(board, id) + "/comments", Map.of("content", text)));
    }

    private int secret(HttpClient client, Board board, long id, boolean secret) throws Exception {
        return submitForm(client, post(board, id), post(board, id) + "/secret", Map.of("secret", String.valueOf(secret))).statusCode();
    }

    private int edit(HttpClient client, Board board, long id, String content, boolean secret) throws Exception {
        var fields = new HashMap<>(fields("고친 제목", content, false));
        if (secret) {
            fields.put("secret", "true");
        }
        return submitForm(client, "/boards/" + board.getCode() + "/write", post(board, id) + "/edit", fields).statusCode();
    }

    private int opens(HttpClient client, Board board, long id) throws Exception {
        return get(client, post(board, id)).statusCode();
    }

    @Test
    void anAnsweredPostIsNotEditedButClosedToAllButWhoCommented() throws Exception {
        var asker = member("anp-asker");
        var vendor = member("anp-vendor");
        var other = member("anp-other");
        long id = write(asker, quotes, "서버 견적", "처음 사양");
        assertThat(edit(asker, quotes, id, "고친 사양", false)).as("nobody answered yet").isEqualTo(302);
        comment(asker, quotes, id, "덧붙입니다 여러분");
        assertThat(page(asker, post(quotes, id))).as("one's own comment locks nothing").contains(post(quotes, id) + "/edit")
                .doesNotContain("own-secret-button");
        comment(vendor, quotes, id, "삼백만 원입니다");

        assertThat(page(asker, post(quotes, id))).contains("data-refused=\"다른 회원의 댓글이 달린 글은 수정할 수 없습니다.\"", "own-secret-button",
                "나와 댓글 단 회원, 관리자만 봅니다.").doesNotContain("href=\"" + post(quotes, id) + "/edit\"");
        assertThat(get(asker, post(quotes, id) + "/edit").statusCode()).isEqualTo(409);
        assertThat(edit(asker, quotes, id, "비운 내용", false)).isEqualTo(409);
        assertThat(page(vendor, post(quotes, id))).contains("고친 사양").doesNotContain("own-secret-button", "비운 내용");

        assertThat(secret(vendor, quotes, id, true)).as("only its author").isEqualTo(403);
        assertThat(secret(asker, quotes, id, true)).isEqualTo(302);
        assertThat(opens(asker, quotes, id)).isEqualTo(200);
        assertThat(opens(vendor, quotes, id)).isEqualTo(200);
        assertThat(opens(other, quotes, id)).isEqualTo(403);
        assertThat(opens(browser(), quotes, id)).isNotEqualTo(200);

        assertThat(secret(asker, quotes, id, false)).isEqualTo(302);
        assertThat(opens(other, quotes, id)).isEqualTo(200);
    }

    @Test
    void aPostAModeratorLockedOrThatWasSecretBeforeStaysClosed() throws Exception {
        var asker = member("anp-asker");
        var vendor = member("anp-vendor");
        long locked = write(asker, quotes, "잠글 글", "본문");
        comment(vendor, quotes, locked, "의견 하나 답니다");
        assertThat(secret(member("anp-manager"), quotes, locked, true)).isEqualTo(302);
        assertThat(opens(vendor, quotes, locked)).isEqualTo(403);

        set(false, false);
        try {
            long before = write(asker, quotes, "켜기 전 글", "본문");
            comment(vendor, quotes, before, "의견 둘 답니다");
            assertThat(edit(asker, quotes, before, "본문", true)).isEqualTo(302);
            assertThat(opens(vendor, quotes, before)).isEqualTo(403);
            set(true, false);
            assertThat(opens(vendor, quotes, before)).as("closed before the setting").isEqualTo(403);
            assertThat(edit(asker, quotes, before, "또 고침", true)).isEqualTo(302);
            assertThat(opens(vendor, quotes, before)).as("saving it again opens nothing").isEqualTo(403);

            long after = write(asker, quotes, "켠 뒤 글", "본문");
            comment(vendor, quotes, after, "의견 셋 답니다");
            assertThat(edit(asker, quotes, after, "본문", true)).isEqualTo(302);
            assertThat(opens(vendor, quotes, after)).isEqualTo(200);
        } finally {
            set(true, true);
        }
    }

    @Test
    void aReplyLocksItTooAndAManagerEditsTheirOwn() throws Exception {
        var manager = member("anp-manager");
        var other = member("anp-other");
        long own = write(manager, quotes, "안내", "본문");
        comment(other, quotes, own, "잘 봤습니다 정말");
        assertThat(edit(manager, quotes, own, "고친 안내", false)).isEqualTo(302);

        var asker = member("anp-asker");
        long replied = write(asker, quotes, "답글 받을 글", "본문");
        reply(other, quotes, replied, "답글입니다");
        assertThat(edit(asker, quotes, replied, "비움", false)).isEqualTo(409);

        long free = write(asker, plain, "보통 글", "본문");
        comment(other, plain, free, "보통 댓글입니다");
        assertThat(edit(asker, plain, free, "고침", true)).as("a board without the settings").isEqualTo(302);
        assertThat(opens(other, plain, free)).isEqualTo(403);
    }

    @Test
    void theBoardSetsHowManyCommentsOfOthersLockAPost() throws Exception {
        var asker = member("anp-asker");
        var vendor = member("anp-vendor");
        jdbcTemplate.update("UPDATE boards SET edit_lock_comments = 2, delete_lock_comments = 3 WHERE id = ?", plain.getId());
        try {
            long id = write(asker, plain, "세는 글", "본문");
            comment(vendor, plain, id, "첫 번째 의견입니다");
            comment(asker, plain, id, "제 댓글은 세지 않아요");
            assertThat(edit(asker, plain, id, "고침", false)).isEqualTo(302);
            comment(vendor, plain, id, "두 번째 의견입니다");
            assertThat(page(asker, post(plain, id))).contains("다른 회원의 댓글이 2개 이상 달린 글은 수정할 수 없습니다.");
            assertThat(edit(asker, plain, id, "또 고침", false)).isEqualTo(409);
            long kept = write(asker, plain, "못 지우는 글", "본문");
            for (var text : List.of("하나 의견입니다", "둘 의견입니다요", "셋 의견입니다요")) {
                comment(vendor, plain, kept, text);
            }
            submitForm(asker, post(plain, id), post(plain, id) + "/delete", Map.of());
            submitForm(asker, post(plain, kept), post(plain, kept) + "/delete", Map.of());
            assertThat(get(asker, post(plain, id)).statusCode()).as("two of three").isEqualTo(404);
            assertThat(get(asker, post(plain, kept)).statusCode()).isEqualTo(200);
        } finally {
            jdbcTemplate.update("UPDATE boards SET edit_lock_comments = 0, delete_lock_comments = 1 WHERE id = ?", plain.getId());
        }
    }

    @Test
    void theAppHasTheSameRules() throws Exception {
        var asker = appToken("anp-asker", PASSWORD);
        var vendor = appToken("anp-vendor", PASSWORD);
        long id = write(member("anp-asker"), quotes, "앱 견적", "앱 사양");
        var path = "/api/v1/boards/" + quotes.getCode() + "/articles/" + id;
        assertThat(appCall("GET", path, asker, null).body()).contains("\"own\":{\"secretReaders\":");
        assertThat(appCall("POST", path + "/comments", vendor, "{\"content\":\"이백만 원입니다\"}").statusCode()).isEqualTo(201);
        assertThat(appCall("GET", path, asker, null).body()).contains("\"editRefusal\":\"다른 회원의 댓글이 달린", "\"secretAsk\":\"비밀글로 바꿀까요?");
        assertThat(appCall("GET", path, vendor, null).body()).doesNotContain("\"own\"");
        assertThat(appCall("PUT", path, asker, "{\"title\":\"제목\",\"content\":\"비움\"}").statusCode()).isEqualTo(409);
        assertThat(appCall("PUT", path + "/secret", vendor, "{\"secret\":true}").statusCode()).isEqualTo(403);
        assertThat(appCall("PUT", path + "/secret", asker, "{\"secret\":true}").statusCode()).isEqualTo(200);
        assertThat(appCall("GET", path, vendor, null).statusCode()).isEqualTo(200);
        assertThat(appCall("GET", path, appToken("anp-other", PASSWORD), null).statusCode()).isEqualTo(403);
    }

    @Test
    void aClosedTradeIsNotOpenedAgainThisWay() throws Exception {
        var asker = member("anp-asker");
        long id = write(asker, quotes, "끝난 거래", "본문");
        comment(member("anp-vendor"), quotes, id, "제가 살게요 바로");
        jdbcTemplate.update("UPDATE boards SET skin = 'market' WHERE id = ?", quotes.getId());
        try {
            jdbcTemplate.update("UPDATE articles SET extra_1 = 'SOLD', is_secret = true WHERE id = ?", id);
            assertThat(secret(asker, quotes, id, false)).isEqualTo(409);
        } finally {
            jdbcTemplate.update("UPDATE boards SET skin = 'basic' WHERE id = ?", quotes.getId());
        }
    }
}
