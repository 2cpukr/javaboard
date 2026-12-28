package com.javaboard.controller.minigame;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import com.javaboard.service.minigame.commentbot.CommentBotSettings;
import com.javaboard.service.qna.QnaBoardSkin;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The comment bot (minigame.comment_bot.*): off by default, then at 100% it congratulates a new post as the bot member
 * and gives the author points within the range, once a day per member, only on the named boards; its comment keeps
 * the author from deleting the post, and once it is gone the points go back with the post. It never comments on Q&A and
 * 한줄 boards, where that would lock the member's post. Usernames start with "cbot-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CommentBotTest extends BoardWebTest {

    private Board lucky;
    private Board other;

    @BeforeAll
    void seed() {
        members(Map.of("cbot-bot", "축하봇", "cbot-writer", "봇글쓴이", "cbot-daily", "봇하루",
                "cbot-asker", "봇질문자"));
        set("point.enabled", "true");
        set("point.login", "0");
        var group = openGroup("cbot_group", "봇 그룹");
        lucky = board(group, "cbot_lucky", "봇 게시판", true);
        other = board(group, "cbot_other", "봇 없는 게시판", true);
        set(CommentBotSettings.MEMBER_KEY, "cbot-bot");
        set(CommentBotSettings.PERCENT_KEY, "100");
        set(CommentBotSettings.MIN_POINTS_KEY, "30");
        set(CommentBotSettings.MAX_POINTS_KEY, "40");
        set(CommentBotSettings.BOARDS_KEY, "cbot_lucky, nothing");
    }

    @AfterAll
    void off() {
        set(CommentBotSettings.ENABLED_KEY, "false");
        set(CommentBotSettings.MEMBER_KEY, "");
        set(CommentBotSettings.PERCENT_KEY, "10");
        set(CommentBotSettings.BOARDS_KEY, "");
        set("point.enabled", "false");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    private long botPoints(String username) {
        return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(h.delta_points), 0) FROM point_histories h "
                + "JOIN users u ON u.id = h.user_id WHERE u.username = ? AND h.ref_action = 'COMMENT_BOT'", Long.class, username);
    }

    private int botComments(long article) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments c JOIN users u ON u.id = c.author_id "
                + "WHERE c.article_id = ? AND u.username = 'cbot-bot'", Integer.class, article);
    }

    @Test
    void offByDefaultThenCongratulatesOncePerDayAndTakesBackOnDelete() throws Exception {
        var writer = member("cbot-writer");
        long quiet = write(writer, lucky, "봇 꺼짐", "본문");
        assertThat(botComments(quiet)).isZero();

        set(CommentBotSettings.ENABLED_KEY, "true");
        long elsewhere = write(writer, other, "다른 게시판", "본문");
        assertThat(botComments(elsewhere)).as("not a bot board").isZero();

        long article = write(writer, lucky, "행운의 글", "본문");
        assertThat(botComments(article)).isEqualTo(1);
        long given = botPoints("cbot-writer");
        assertThat(given).isBetween(30L, 40L);
        assertThat(page(writer, "/boards/cbot_lucky/" + article)).contains("축하봇", "축하합니다! 행운의 댓글 봇이 " + given + " 포인트를 드려요.");

        long again = write(writer, lucky, "또 쓴 글", "본문");
        assertThat(botComments(again)).as("once a day").isZero();

        // The bot's comment is another member's comment: the post cannot be deleted to write it again.
        var path = "/boards/cbot_lucky/" + article;
        assertThat(submitForm(writer, path, path + "/delete", Map.of()).statusCode()).isEqualTo(409);
        assertThat(botPoints("cbot-writer")).isEqualTo(given);
        long comment = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, article);
        submitForm(member("cbot-bot"), path, path + "/comments/" + comment + "/delete", Map.of());
        assertThat(location(submitForm(writer, path, path + "/delete", Map.of()))).contains("deleted");
        assertThat(botPoints("cbot-writer")).as("stays with the author").isEqualTo(given);
    }

    @Test
    void questionsAndOneLinePostsStayTheirAuthors() throws Exception {
        var group = openGroup("cbot_skins", "봇 스킨 그룹");
        var questions = board(group, "cbot_qna", "봇 질문", true);
        var lines = board(group, "cbot_line", "봇 한줄", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", QnaBoardSkin.ID, questions.getId());
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", OneLineBoardSkin.ID, lines.getId());
        set(CommentBotSettings.BOARDS_KEY, "cbot_qna, cbot_line");
        set(CommentBotSettings.ENABLED_KEY, "true");
        try {
            var asker = member("cbot-asker");
            long question = write(asker, questions, "봇에게 묻지 않은 질문", "질문 내용입니다");
            assertThat(botComments(question)).isZero();
            var path = "/boards/cbot_qna/" + question;
            assertThat(location(submitForm(asker, path, path + "/delete", Map.of()))).contains("deleted");

            var written = location(submitForm(asker, "/boards/cbot_line", "/boards/cbot_line/lines", Map.of("text", "오늘 날씨가 좋네요")));
            long line = Long.parseLong(written.substring(written.lastIndexOf('-') + 1));
            assertThat(botComments(line)).isZero();
            assertThat(submitForm(asker, "/boards/cbot_line", "/boards/cbot_line/" + line + "/delete", Map.of()).statusCode())
                    .as("the author deletes their own line").isEqualTo(302);
            assertThat(botPoints("cbot-asker")).isZero();
        } finally {
            set(CommentBotSettings.ENABLED_KEY, "false");
            set(CommentBotSettings.BOARDS_KEY, "cbot_lucky, nothing");
        }
    }

    @Test
    void theBotItselfAndAZeroChanceGetNothing() throws Exception {
        set(CommentBotSettings.ENABLED_KEY, "true");
        try {
            long own = write(member("cbot-bot"), lucky, "봇이 쓴 글", "본문");
            assertThat(botComments(own)).isZero();
            set(CommentBotSettings.PERCENT_KEY, "0");
            long none = write(member("cbot-daily"), lucky, "확률 0", "본문");
            assertThat(botComments(none)).isZero();
            assertThat(botPoints("cbot-daily")).isZero();
        } finally {
            set(CommentBotSettings.PERCENT_KEY, "100");
            set(CommentBotSettings.ENABLED_KEY, "false");
        }
    }
}
