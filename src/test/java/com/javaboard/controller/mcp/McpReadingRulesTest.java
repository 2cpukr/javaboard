package com.javaboard.controller.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import com.javaboard.service.message.MessageBlockService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An AI app reads for a member by the web's rules: it never spends the member's points (a post that costs them is
 * named with its price and address, a refused one takes nothing), and what members the reader blocked wrote is covered.
 * Usernames start with "mcpr-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpReadingRulesTest extends McpTestSupport {

    private static final int PRICE = 5;

    @Autowired
    private BoardPointSettingsRepository boardPoints;

    @Autowired
    private MessageBlockService blocks;

    private Board paid;
    private Board board;
    private Board lines;

    @BeforeAll
    void seed() {
        members(Map.of("mcpr-writer", "엠씨작가", "mcpr-reader", "엠씨독자", "mcpr-hider", "엠씨감춤",
                "mcpr-blocker", "엠씨막는이", "mcpr-blocked", "엠씨막힌이"));
        var group = openGroup("mcpr_group", "엠씨피 규칙 그룹");
        paid = board(group, "mcpr_paid", "엠씨피 유료", true);
        board = board(group, "mcpr_free", "엠씨피 무료", true);
        lines = board(group, "mcpr_line", "엠씨피 한줄", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", OneLineBoardSkin.ID, lines.getId());
        reads(-PRICE);
    }

    @AfterEach
    void pointsOff() {
        siteSettings().set("point.enabled", "false");
        reads(-PRICE);
    }

    private void reads(int points) {
        var rules = boardPoints.findById(paid.getId()).orElseGet(() -> new BoardPointSettings(paid.getId()));
        rules.change(true, 0, points, 0, 0, 0, 0);
        boardPoints.save(rules);
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private static String read(Board board, long post) {
        return "{\"board\":\"" + board.getCode() + "\",\"id\":" + post + "}";
    }

    @Test
    void aPostThatCostsPointsIsNamedWithItsPriceNotRead() throws Exception {
        open();
        siteSettings().set("point.enabled", "true");
        var writer = member("mcpr-writer");
        long post = write(writer, paid, "유료 정보 글", "돈내고 보는 본문");
        var token = accessToken("mcpr-reader", "유료 앱");
        jdbcTemplate.update("UPDATE users SET points = 12 WHERE username = 'mcpr-reader'");

        var refusal = toolError(MEMBER, token, "read_post", read(paid, post));
        assertThat(refusal).contains(PRICE + "점", "/boards/mcpr_paid/" + post).doesNotContain("돈내고 보는 본문");
        assertThat(points("mcpr-reader")).as("not opened").isEqualTo(12);
        assertThat(toolError(GUEST, null, "read_post", read(paid, post))).contains("로그인한 회원만");
        assertThat(tool(MEMBER, accessToken("mcpr-writer", "작가 앱"), "read_post", read(paid, post)))
                .as("the author reads free").contains("돈내고 보는 본문");

        page(member("mcpr-reader"), "/boards/mcpr_paid/" + post);
        assertThat(points("mcpr-reader")).isEqualTo(7);
        assertThat(tool(MEMBER, token, "read_post", read(paid, post))).as("paid for on the web").contains("돈내고 보는 본문");
        assertThat(points("mcpr-reader")).isEqualTo(7);
    }

    @Test
    void aRefusedPostChangesNoPoints() throws Exception {
        open();
        siteSettings().set("point.enabled", "true");
        reads(3);
        var hider = member("mcpr-hider");
        long hidden = write(hider, paid, "감춘 글", "감춘 본문");
        long shown = write(member("mcpr-writer"), paid, "보이는 글", "보이는 본문");
        submitForm(hider, "/my/profile", "/my/ai", Map.of("hide", "true"));
        var token = accessToken("mcpr-reader", "거절 앱");
        long before = points("mcpr-reader");

        assertThat(toolError(MEMBER, token, "read_post", read(paid, hidden))).contains("AI에 공개하지 않은");
        assertThat(toolError(MEMBER, token, "read_post", "{\"board\":\"mcpr_paid\",\"id\":" + shown + ",\"part\":9}"))
                .contains("1부분까지");
        assertThat(toolError(MEMBER, token, "read_post", "{\"board\":\"mcpr_paid\",\"id\":" + shown + ",\"comment_page\":0}"))
                .contains("comment_page");
        assertThat(points("mcpr-reader")).isEqualTo(before);

        assertThat(tool(MEMBER, token, "read_post", read(paid, shown))).contains("보이는 본문");
        assertThat(points("mcpr-reader")).as("a post that is read gives its points").isEqualTo(before + 3);
    }

    /** 목록 범위 "본인 글만": read by its author alone, as on the web. */
    @Test
    void aBoardOfOwnPostsGivesOthersNothing() throws Exception {
        open();
        long post = write(member("mcpr-writer"), board, "내 문의", "나만 볼 본문");
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", board.getId());
        try {
            assertThat(toolError(GUEST, null, "read_post", read(board, post))).doesNotContain("나만 볼 본문");
            assertThat(toolError(MEMBER, accessToken("mcpr-reader", "남의 앱"), "read_post", read(board, post)))
                    .doesNotContain("나만 볼 본문");
            assertThat(tool(MEMBER, accessToken("mcpr-writer", "내 앱"), "read_post", read(board, post)))
                    .contains("나만 볼 본문");
        } finally {
            jdbcTemplate.update("UPDATE boards SET list_scope = 'ALL' WHERE id = ?", board.getId());
        }
    }

    /** The first page has a notice above the posts and in its place (as the web's); an AI app hears of it once. */
    @Test
    void aNoticeIsListedOnce() throws Exception {
        open();
        long notice = write(member("mcpr-writer"), board, "한 번만 알릴 공지", "내용");
        jdbcTemplate.update("UPDATE articles SET is_notice = TRUE WHERE id = ?", notice);
        var posts = tool(MEMBER, accessToken("mcpr-writer", "공지 앱"), "list_posts", "{\"board\":\"mcpr_free\"}");
        assertThat(posts.split("한 번만 알릴 공지", -1)).hasSize(2);
    }

    @Test
    void whatABlockedMemberWroteIsCoveredAsOnTheWeb() throws Exception {
        open();
        siteSettings().set("point.enabled", "true");
        var blocked = member("mcpr-blocked");
        long covered = write(blocked, board, "막힌이의 글", "막힌이의 본문");
        long costly = write(blocked, paid, "막힌이의 유료 글", "막힌이의 유료 본문");
        long other = write(member("mcpr-writer"), board, "보통 글", "보통 본문");
        submitForm(blocked, "/boards/mcpr_free/" + other, "/boards/mcpr_free/" + other + "/comments",
                Map.of("content", "막힌이의 댓글"));
        submitForm(blocked, "/boards/mcpr_line", "/boards/mcpr_line/lines", Map.of("text", "막힌이의 한 줄"));
        long line = jdbcTemplate.queryForObject("SELECT MAX(id) FROM articles WHERE board_id = ?", Long.class, lines.getId());
        var token = accessToken("mcpr-blocker", "차단 앱");
        long before = points("mcpr-blocker");
        assertThat(tool(MEMBER, token, "read_post", read(board, covered))).contains("엠씨막힌이", "막힌이의 본문");

        blocks.block(Long.valueOf(userId("mcpr-blocker")), "엠씨막힌이");

        assertThat(tool(MEMBER, token, "list_posts", "{\"board\":\"mcpr_free\"}")).contains("차단한 회원", "막힌이의 글", "엠씨작가")
                .doesNotContain("엠씨막힌이");
        var post = tool(MEMBER, token, "read_post", read(board, covered));
        assertThat((String) JsonPath.read(post, "$.author")).isEqualTo("차단한 회원");
        assertThat((String) JsonPath.read(post, "$.text")).isEqualTo("차단한 회원의 글입니다.");
        assertThat((String) JsonPath.read(post, "$.title")).as("the title stays, as on the web").isEqualTo("막힌이의 글");
        assertThat(tool(MEMBER, token, "read_post", read(board, other))).contains("보통 본문", "차단한 회원의 댓글입니다.")
                .doesNotContain("엠씨막힌이", "막힌이의 댓글");

        assertThat(tool(MEMBER, token, "list_posts", "{\"board\":\"mcpr_line\"}")).contains("차단한 회원의 글입니다.")
                .doesNotContain("막힌이의 한 줄");
        assertThat(tool(MEMBER, token, "read_post", read(lines, line))).doesNotContain("막힌이의 한 줄", "엠씨막힌이");

        assertThat(tool(MEMBER, token, "read_post", read(paid, costly))).as("covered: nothing to pay for")
                .contains("차단한 회원의 글입니다.").doesNotContain("막힌이의 유료 본문");
        assertThat(points("mcpr-blocker")).isEqualTo(before);
        assertThat(tool(GUEST, null, "read_post", read(board, covered))).as("others see it").contains("막힌이의 본문");
    }
}
