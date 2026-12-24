package com.javaboard.controller.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 마이페이지 "신고 내역": the member sees the posts and comments they reported with where handling stands; nobody else
 * sees their list; the tab and page exist only while some open board takes reports. Usernames start with "myrpt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MyReportsTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("myrpt-writer", "신고될이", "myrpt-reporter", "내가신고", "myrpt-other", "남의신고"));
        board = boardRepository.save(new Board(openGroup("myrpt_group", "내 신고 그룹"), "myrpt_on",
                new BoardSettings("myrpt_on", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true)));
    }

    @Test
    void theReporterSeesWhatTheyReportedAndItsState() throws Exception {
        var writer = confirmedMember("myrpt-writer");
        long article = write(writer, board, "신고될 글 제목", "본문");
        var path = "/boards/myrpt_on/" + article;
        var commented = submitForm(writer, path, path + "/comments", Map.of("content", "신고될 댓글 내용"));
        var matcher = COMMENT_ID.matcher(location(commented));
        assertThat(matcher.find()).isTrue();
        long comment = Long.parseLong(matcher.group(1));

        var reporter = confirmedMember("myrpt-reporter");
        assertThat(page(reporter, "/my/reports")).contains("신고한 글·댓글·쪽지가 없습니다.");
        submitForm(reporter, path, path + "/report", Map.of("reason", "스팸·광고"));
        submitForm(reporter, path, path + "/comments/" + comment + "/report", Map.of("reason", "욕설·비방"));

        var mine = page(reporter, "/my/reports");
        assertThat(mine).contains("[게시글]", "신고될 글 제목", "[댓글]", "신고될 댓글 내용",
                "스팸·광고", "욕설·비방", "미처리", "href=\"" + path + "\"",
                "href=\"" + path + "?c=" + comment + "\"");
        assertThat(mine.indexOf("[댓글]")).as("newest first").isLessThan(mine.indexOf("[게시글]"));
        // 내 정보 leads to it with how many there are, and has no line for someone who reported nothing.
        assertThat(page(reporter, "/my/profile")).satisfies(inOrder("id=\"my-reports-link\"", "내 신고", "2건"));
        assertThat(page(writer, "/my/profile")).doesNotContain("my-reports-link");

        jdbcTemplate.update("UPDATE board_reports SET status = 'DONE' WHERE target_type = 'ARTICLE' AND target_id = ?", article);
        assertThat(page(reporter, "/my/reports")).contains("처리 완료");
        assertThat(page(confirmedMember("myrpt-other"), "/my/reports")).as("only one's own")
                .contains("신고한 글·댓글·쪽지가 없습니다.").doesNotContain("신고될 글 제목");
        assertThat(page(writer, "/my/reports")).as("the reported member is not told").doesNotContain("신고될 글 제목");
    }

    @Test
    void thereIsNoListWhileNoBoardTakesReports() throws Exception {
        var on = jdbcTemplate.queryForList("SELECT id FROM boards WHERE use_report = TRUE", Long.class);
        jdbcTemplate.update("UPDATE boards SET use_report = FALSE");
        // Nor messages (report.messages).
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = 'report.messages'");
        try {
            var reporter = confirmedMember("myrpt-reporter");
            assertThat(page(reporter, "/my/profile")).as("whatever was reported before").doesNotContain("my-reports-link")
                    .contains("my-blocks-link");
            assertThat(get(reporter, "/my/reports").statusCode()).isEqualTo(404);
        } finally {
            on.forEach(id -> jdbcTemplate.update("UPDATE boards SET use_report = TRUE WHERE id = ?", id));
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = 'report.messages'");
        }
    }
}
