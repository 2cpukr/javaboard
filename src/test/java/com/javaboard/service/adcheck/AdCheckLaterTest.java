package com.javaboard.service.adcheck;

import com.javaboard.controller.adcheck.AdCheckTestSupport;
import com.javaboard.domain.board.Board;
import com.javaboard.service.ai.AiChat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** What no AI could look at, the day's limit reached or none answering, is looked at later. Usernames start with "adlat-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdCheckLaterTest extends AdCheckTestSupport {

    @Autowired
    private AdCheckLater later;
    @Autowired
    private AdChecker checker;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("adlat-writer", "나중에봄"));
        board = board(openGroup("adlat_group", "나중 그룹"), "adlat_on", "나중에 보는 곳", true);
        grantDefaults("BOARD", board.getId());
        jdbcTemplate.update("UPDATE boards SET find_ads = TRUE WHERE id = ?", board.getId());
    }

    private long post(String title) throws Exception {
        long id = write(member("adlat-writer"), board, title, "본문");
        looked();
        return id;
    }

    private void noAiAnswers(Class<? extends RuntimeException> how) {
        doThrow(mock(how)).when(ai).ask(any(), any(), anyString(), anyList(), anyInt());
    }

    private int usedToday() {
        return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(asked), 0) FROM ad_check_days", Integer.class);
    }

    private int limitAlerts() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM admin_alerts WHERE kind = 'AD_CHECK_LIMIT'", Integer.class);
    }

    @Test
    void whatIsOverTheLimitWaitsAndTheAdministratorsAreToldOnce() throws Exception {
        siteSettings().put(AdCheckSettings.LIMIT_KEY, 1);
        post("한도 안의 글");
        long first = post("한도 밖의 글 1");
        long second = post("한도 밖의 글 2");
        assertThat(waiting()).isEqualTo(2);
        assertThat(limitAlerts()).isOne();
        later.work();
        assertThat(waiting()).as("nothing is left of the day").isEqualTo(2);
        askedTimes(1);

        // The next day.
        jdbcTemplate.update("DELETE FROM ad_check_days");
        siteSettings().put(AdCheckSettings.LIMIT_KEY, 100_000);
        later.work();
        assertThat(waiting()).isZero();
        assertThat(reports("ARTICLE", first)).hasSize(1);
        assertThat(reports("ARTICLE", second)).hasSize(1);
        var asked = ArgumentCaptor.forClass(String.class);
        verify(ai, times(3)).ask(any(), any(), asked.capture(), anyList(), anyInt());
        assertThat(asked.getAllValues().get(1)).as("the newest first").contains("한도 밖의 글 2");
    }

    @Test
    void whatNoAiAnswersWaitsUntilOneDoes() throws Exception {
        siteSettings().put(AdCheckSettings.LIMIT_KEY, 100_000);
        noAiAnswers(AiChat.Refused.class);
        long refused = post("잔액이 없을 때 쓴 글");
        checker.dropped(String.valueOf(refused));
        assertThat(waiting()).as("kept once").isOne();
        assertThat(usedToday()).as("a refusal costs nothing").isZero();
        long other = post("잔액이 없을 때 쓴 다른 글");

        later.work();
        noAiAnswers(AiChat.Unavailable.class);
        later.work();
        askedTimes(4);
        assertThat(jdbcTemplate.queryForList("SELECT tries FROM ad_check_waiting", Integer.class))
                .as("one tried in each go, not the same one again").containsExactly(1, 1);
        assertThat(usedToday()).isZero();

        answer(AD);
        later.work();
        assertThat(waiting()).isZero();
        assertThat(reports("ARTICLE", refused)).hasSize(1);
        assertThat(reports("ARTICLE", other)).hasSize(1);
    }

    @Test
    void whatIsGoneClosedOrTooOldIsForgottenWithoutAsking() throws Exception {
        noAiAnswers(AiChat.Refused.class);
        long secret = post("그새 비밀글이 된 글");
        long old = post("한 달 넘은 글");
        checker.dropped("987654321");
        checker.dropped("c987654321");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        jdbcTemplate.update("UPDATE ad_check_waiting SET created_at = DATEADD('DAY', -31, created_at) WHERE target_id = ?", old);
        answer(AD);
        later.work();
        assertThat(waiting()).isZero();
        askedTimes(2);
    }

    @Test
    void aLaterEditThatIsLookedAtEndsTheWait() throws Exception {
        noAiAnswers(AiChat.Refused.class);
        long article = post("고칠 글");
        answer(NO_AD);
        var path = "/boards/adlat_on/" + article + "/edit";
        submitForm(member("adlat-writer"), path, path, fields("고칠 글", "고침", false));
        looked();
        assertThat(waiting()).isZero();
    }

    /** What waited may use as much of the limit as the day is over; the rest is for the posts still to come. */
    @Test
    void newPostsKeepTheirShareOfTheDay() {
        assertThat(AdCheckBudget.spare(500, Duration.ZERO)).isOne();
        assertThat(AdCheckBudget.spare(500, Duration.ofHours(12))).isEqualTo(250);
        assertThat(AdCheckBudget.spare(500, Duration.ofHours(24))).isEqualTo(500);
        assertThat(AdCheckBudget.spare(500, Duration.ofHours(25))).as("a day of 25 hours").isEqualTo(500);
        assertThat(AdCheckBudget.spare(1, Duration.ofHours(3))).isOne();
    }
}
