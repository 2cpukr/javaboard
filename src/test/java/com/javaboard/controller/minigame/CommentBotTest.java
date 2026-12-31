package com.javaboard.controller.minigame;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.service.board.ArticleCopyService;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import com.javaboard.service.minigame.commentbot.CommentBotSettings;
import com.javaboard.service.qna.QnaBoardSkin;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.EnumSet;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The comment bot (minigame.comment_bot.*): off by default, then at 100% it congratulates a new post under its own
 * name, without a member account, and gives the author points within the range, once a day per member, only on the named
 * boards; the author deletes the post with its comment and gives the points back; its comment counts nowhere as another member's. It never comments on Q&A and
 * 한줄 boards, where that would lock the member's post. Usernames start with "cbot-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CommentBotTest extends BoardWebTest {

    @Autowired
    private ArticleCommentRepository comments;
    @Autowired
    private ArticleCopyService copies;

    private Board lucky;
    private Board other;

    @BeforeAll
    void seed() {
        members(Map.of("cbot-keeper", "봇지기", "cbot-writer", "봇글쓴이", "cbot-daily", "봇하루",
                "cbot-asker", "봇질문자", "cbot-editor", "봇고침이", "cbot-counted", "봇댓글수",
                "cbot-hidden", "봇댓글없음", "cbot-moderated", "봇관리삭제", "cbot-retry", "봇다시쓰기"));
        set("point.enabled", "true");
        set("point.login", "0");
        var group = openGroup("cbot_group", "봇 그룹");
        lucky = board(group, "cbot_lucky", "봇 게시판", true);
        other = board(group, "cbot_other", "봇 없는 게시판", true);
        set(CommentBotSettings.NAME_KEY, "축하봇");
        grantDefaults("BOARD", lucky.getId());
        allow("BOARD", lucky.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("cbot-keeper"));
        set(CommentBotSettings.PERCENT_KEY, "100");
        set(CommentBotSettings.MIN_POINTS_KEY, "30");
        set(CommentBotSettings.MAX_POINTS_KEY, "40");
        set(CommentBotSettings.BOARDS_KEY, "cbot_lucky, nothing");
    }

    @AfterAll
    void off() {
        set(CommentBotSettings.ENABLED_KEY, "false");
        set(CommentBotSettings.NAME_KEY, CommentBotSettings.DEFAULT_NAME);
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
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments "
                + "WHERE article_id = ? AND site_writer = 'comment-bot' AND author_id IS NULL", Integer.class, article);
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

        // The author deletes the post with the bot's comment on it: the points go back.
        var path = "/boards/cbot_lucky/" + article;
        long balance = points("cbot-writer");
        assertThat(location(submitForm(writer, path, path + "/delete", Map.of()))).contains("deleted");
        assertThat(botComments(article)).isZero();
        assertThat(botPoints("cbot-writer")).as("taken back").isZero();
        assertThat(points("cbot-writer")).isEqualTo(balance - given);
        assertThat(botComments(write(writer, lucky, "지우고 다시 쓴 글", "본문"))).as("still once a day").isZero();
    }

    /** With the bot off again and its comment deleted by a manager the author still gives the points back; a manager's deletion takes none. */
    @Test
    void takesBackWhoeverRemovedItsCommentButNotOnAManagersDeletion() throws Exception {
        set(CommentBotSettings.ENABLED_KEY, "true");
        long hidden;
        long moderated;
        try {
            hidden = write(member("cbot-hidden"), lucky, "봇 댓글만 지워진 글", "본문");
            moderated = write(member("cbot-moderated"), lucky, "관리자가 지울 글", "본문");
        } finally {
            set(CommentBotSettings.ENABLED_KEY, "false");
        }
        long given = botPoints("cbot-moderated");
        assertThat(given).isPositive();
        assertThat(botPoints("cbot-hidden")).isPositive();

        var keeper = member("cbot-keeper");
        var path = "/boards/cbot_lucky/" + hidden;
        long comment = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, hidden);
        submitForm(keeper, path, path + "/comments/" + comment + "/delete", Map.of());
        assertThat(botPoints("cbot-hidden")).as("the comment alone takes nothing").isPositive();
        assertThat(location(submitForm(member("cbot-hidden"), path, path + "/delete", Map.of()))).contains("deleted");
        assertThat(botPoints("cbot-hidden")).isZero();

        path = "/boards/cbot_lucky/" + moderated;
        assertThat(location(submitForm(keeper, path, path + "/delete", Map.of()))).contains("deleted");
        assertThat(botPoints("cbot-moderated")).isEqualTo(given);
    }

    /** Whoever deletes a post of their own, even one the bot did not visit, sees no more of it that day. */
    @Test
    void staysAwayForTheDayAfterADeletion() throws Exception {
        set(CommentBotSettings.ENABLED_KEY, "true");
        set(CommentBotSettings.DAILY_KEY, "5");
        try {
            var writer = member("cbot-retry");
            assertThat(botComments(write(writer, lucky, "당첨된 글", "본문"))).isEqualTo(1);
            set(CommentBotSettings.PERCENT_KEY, "0");
            long missed = write(writer, lucky, "당첨 안 된 글", "본문");
            assertThat(botComments(missed)).isZero();
            set(CommentBotSettings.PERCENT_KEY, "100");
            long given = botPoints("cbot-retry");
            var path = "/boards/cbot_lucky/" + missed;
            assertThat(location(submitForm(writer, path, path + "/delete", Map.of()))).contains("deleted");
            long again = write(writer, lucky, "지우고 다시 쓴 글", "본문");
            assertThat(botComments(again)).isZero();
            assertThat(botPoints("cbot-retry")).as("the other post keeps its points").isEqualTo(given).isPositive();

            path = "/boards/cbot_lucky/" + again;
            assertThat(location(submitForm(writer, path, path + "/delete", Map.of()))).as("a second one the same day").contains("deleted");
        } finally {
            set(CommentBotSettings.PERCENT_KEY, "100");
            set(CommentBotSettings.DAILY_KEY, "1");
            set(CommentBotSettings.ENABLED_KEY, "false");
        }
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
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

    /** The author hears of it by the bot's name, and pressing that name tells how the bot works, with the numbers of now. */
    @Test
    void itsNameTellsHowItWorksToEveryone() throws Exception {
        set(CommentBotSettings.ENABLED_KEY, "true");
        try {
            var writer = member("cbot-daily");
            long article = write(writer, lucky, "봇이 알리는 글", "본문");
            assertThat(botComments(article)).isEqualTo(1);
            var path = "/boards/cbot_lucky/" + article;
            for (var reader : new HttpClient[] {writer, browser()}) {
                assertThat(page(reader, path)).contains("data-member-name=\"축하봇\"", "100% 확률로 축하 댓글을 달고 30점~40점",
                        "회원마다 하루 1번까지", "정해진 게시판에만");
            }
            assertThat(page(writer, "/notifications")).contains("축하봇").doesNotContain("탈퇴한 회원");
            var app = appCall("GET", "/api/v1/boards/cbot_lucky/articles/" + article + "/comments", appToken("cbot-daily", PASSWORD), null).body();
            assertThat(app).contains("\"author\":\"축하봇\"", "\"siteRules\":[").doesNotContain("authorKey");
            // Turned off, its comments stay and say so; renamed, they show the new name.
            set(CommentBotSettings.ENABLED_KEY, "false");
            set(CommentBotSettings.NAME_KEY, "새축하봇");
            assertThat(page(writer, path)).contains("data-member-name=\"새축하봇\"", "지금은 쉬고 있어");
        } finally {
            set(CommentBotSettings.NAME_KEY, "축하봇");
            set(CommentBotSettings.ENABLED_KEY, "false");
        }
    }

    /** Not another member's comment: the author may still edit where answered posts are locked; nobody earns or reports it. */
    @Test
    void itsCommentIsNoMembers() throws Exception {
        jdbcTemplate.update("UPDATE boards SET edit_lock_comments = 1, use_report = TRUE WHERE id = ?", lucky.getId());
        set(CommentBotSettings.ENABLED_KEY, "true");
        try {
            var writer = member("cbot-editor");
            long article = write(writer, lucky, "고칠 글", "본문");
            long comment = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, article);
            var path = "/boards/cbot_lucky/" + article;
            assertThat(get(writer, path + "/edit").statusCode()).isEqualTo(200);
            assertThat(page(writer, path)).doesNotContain("/comments/" + comment + "/report");
            assertThat(get(writer, path + "/comments/" + comment + "/report").statusCode()).isEqualTo(400);
            // A reply to it is an ordinary comment of its writer.
            assertThat(submitForm(member("cbot-keeper"), path, path + "/comments",
                    Map.of("content", "축하해요", "parentId", String.valueOf(comment))).statusCode()).isEqualTo(302);
            assertThat(get(writer, path + "/edit").statusCode()).as("a member has answered now").isEqualTo(409);
        } finally {
            set(CommentBotSettings.ENABLED_KEY, "false");
            jdbcTemplate.update("UPDATE boards SET edit_lock_comments = 0, use_report = FALSE WHERE id = ?", lucky.getId());
        }
    }

    /** The number is the same everywhere: the list's, the post's, the app's, a visitor's; a copy and a deletion keep it. */
    @Test
    void itsCommentIsNotInTheCommentCount() throws Exception {
        set(CommentBotSettings.ENABLED_KEY, "true");
        try {
            var writer = member("cbot-counted");
            long article = write(writer, lucky, "봇만 댓글 단 글", "본문");
            assertThat(botComments(article)).isEqualTo(1);
            var path = "/boards/cbot_lucky/" + article;
            assertThat(page(writer, path)).contains("축하봇", "data-count=\"0\"");
            assertThat(countOf(article)).isZero();

            var keeper = member("cbot-keeper");
            submitForm(keeper, path, path + "/comments", Map.of("content", "사람이 단 댓글"));
            assertThat(countOf(article)).isEqualTo(1);
            assertThat(page(writer, path)).contains("data-count=\"1\"");
            var app = appCall("GET", "/api/v1/boards/cbot_lucky/articles/" + article + "/comments", appToken("cbot-counted", PASSWORD), null).body();
            assertThat(app).contains("\"count\":1");
            assertThat(comments.countLiveOf(lucky.getId(), article)).isEqualTo(1);
            var live = comments.findLiveOf(lucky.getId(), article);
            assertThat(live.count()).isEqualTo(1);
            var manage = BoardPermissions.of(EnumSet.allOf(AclPermission.class));
            assertThat(countOf(copies.copy(lucky, article, other, Long.valueOf(userId("cbot-keeper")), manage, manage, false)))
                    .as("the member's comment and the copy note").isEqualTo(2);

            long bots = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ? AND site_writer IS NOT NULL",
                    Long.class, article);
            submitForm(keeper, path, path + "/comments/" + bots + "/delete", Map.of());
            assertThat(botComments(article)).isZero();
            assertThat(countOf(article)).as("was not in it").isEqualTo(1);
        } finally {
            set(CommentBotSettings.ENABLED_KEY, "false");
        }
    }

    private int countOf(long article) {
        return jdbcTemplate.queryForObject("SELECT comment_count FROM articles WHERE id = ?", Integer.class, article);
    }

    @Test
    void noMemberTakesItsName() throws Exception {
        var refused = submitForm(browser(), "/register", "/register", signUpFields("cbot-copy", PASSWORD, "축하 봇", "cbot-copy@example.com"));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("이미 사용 중인 닉네임입니다.");
    }

    @Test
    void aZeroChanceGivesNothing() throws Exception {
        set(CommentBotSettings.ENABLED_KEY, "true");
        try {
            set(CommentBotSettings.PERCENT_KEY, "0");
            long none = write(member("cbot-asker"), lucky, "확률 0", "본문");
            assertThat(botComments(none)).isZero();
            assertThat(botPoints("cbot-asker")).isZero();
        } finally {
            set(CommentBotSettings.PERCENT_KEY, "100");
            set(CommentBotSettings.ENABLED_KEY, "false");
        }
    }
}
