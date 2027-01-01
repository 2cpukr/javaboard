package com.javaboard.controller.adcheck;

import com.javaboard.domain.board.Board;
import com.javaboard.service.adcheck.AdCheckSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;

/** Members who joined long ago and wrote a lot are not looked at by AI로 광고 글 찾기. Usernames start with "adold-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LongStandingMembersTest extends AdCheckTestSupport {

    private Board on;
    private HttpClient writer;

    @BeforeAll
    void seed() {
        members(Map.of("adold-writer", "오랜회원"));
        on = board(openGroup("adold_group", "오랜 회원 그룹"), "adold_on", "오랜 회원 게시판", true);
        grantDefaults("BOARD", on.getId());
        jdbcTemplate.update("UPDATE boards SET find_ads = TRUE, secret_mode = 'OPTIONAL' WHERE id = ?", on.getId());
    }

    /** Joined 200 days ago, and one post and one comment so far; three are asked for. */
    @BeforeEach
    void almostLongStanding() throws Exception {
        jdbcTemplate.update("DELETE FROM board_reports WHERE board_id = ?", on.getId());
        jdbcTemplate.update("DELETE FROM article_comments WHERE board_id = ?", on.getId());
        jdbcTemplate.update("DELETE FROM articles WHERE board_id = ?", on.getId());
        joined(200);
        siteSettings().put(AdCheckSettings.SKIP_POSTS_KEY, 3);
        answer(NO_AD);
        writer = member("adold-writer");
        long first = write(writer, on, "첫 글", "본문");
        var post = "/boards/adold_on/" + first;
        assertThat(submitForm(writer, post, post + "/comments", Map.of("content", "댓글")).statusCode()).isEqualTo(302);
        looked();
        clearInvocations(ai);
    }

    private void joined(int daysAgo) {
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE id = ?", Timestamp.from(Instant.now().minus(Duration.ofDays(daysAgo))),
                Long.valueOf(userId("adold-writer")));
    }

    private long post(String title) throws Exception {
        long id = write(writer, on, title, "본문");
        looked();
        return id;
    }

    @Test
    void theThirdPostIsNotLookedAtAnyMore() throws Exception {
        answer(SURE);
        long id = post("셋째");
        askedTimes(0);
        assertThat(reports("ARTICLE", id)).isEmpty();
        siteSettings().put(AdCheckSettings.COMMENTS_KEY, true);
        var post = "/boards/adold_on/" + id;
        assertThat(submitForm(writer, post, post + "/comments", Map.of("content", "댓글 둘")).statusCode()).isEqualTo(302);
        looked();
        askedTimes(0);
    }

    @Test
    void bothAreNeededAndZeroLooksAtEverybody() throws Exception {
        joined(119);
        post("아직 119일");
        askedTimes(1);
        joined(200);
        siteSettings().put(AdCheckSettings.SKIP_POSTS_KEY, 10);
        post("아직 몇 개");
        askedTimes(2);
        siteSettings().put(AdCheckSettings.SKIP_POSTS_KEY, 0);
        post("쓴 수 0");
        askedTimes(3);
        siteSettings().put(AdCheckSettings.SKIP_POSTS_KEY, 1);
        siteSettings().put(AdCheckSettings.SKIP_DAYS_KEY, 0);
        post("가입일 0");
        askedTimes(4);
    }

    @Test
    void secretAndDeletedOnesDoNotCount() throws Exception {
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE board_id = ?", on.getId());
        post("둘째");
        askedTimes(1);
        jdbcTemplate.update("UPDATE article_comments SET is_deleted = TRUE WHERE board_id = ?", on.getId());
        post("셋째지만 둘만 셈");
        askedTimes(2);
        post("셋째");
        askedTimes(2);
    }

    @Test
    void whoWasCaughtIsLookedAtUnlessItWasNoAdvertisement() throws Exception {
        answer(AD);
        siteSettings().put(AdCheckSettings.SKIP_POSTS_KEY, 30);
        long caught = post("광고");
        assertThat(reports("ARTICLE", caught)).hasSize(1);
        siteSettings().put(AdCheckSettings.SKIP_POSTS_KEY, 3);
        answer(NO_AD);
        clearInvocations(ai);
        post("신고가 남아 있음");
        askedTimes(1);
        jdbcTemplate.update("UPDATE board_reports SET status = 'DONE' WHERE target_id = ?", caught);
        post("광고로 확인됨");
        askedTimes(2);
        jdbcTemplate.update("UPDATE board_reports SET status = 'NO_ACTION' WHERE target_id = ?", caught);
        post("광고가 아니었음");
        askedTimes(2);
    }
}
