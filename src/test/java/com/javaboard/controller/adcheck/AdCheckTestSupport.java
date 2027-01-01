package com.javaboard.controller.adcheck;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.adcheck.AdCheckSettings;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.report.AdPauseSettings;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An AI that says what a test tells it to, for the tests of AI로 광고 글 찾기. */
public abstract class AdCheckTestSupport extends BoardWebTest {

    protected static final String AD = "{\"score\":85,\"reason\":\"업체 <링크>로 이끎\"}";
    protected static final String SURE = "{\"score\":90,\"reason\":\"업체 홍보\"}";
    protected static final String NO_AD = "{\"score\":79,\"reason\":\"제품 이야기\"}";

    @MockitoBean
    protected AiChat ai;

    @BeforeEach
    void answersAd() {
        siteSettings().put(AdCheckSettings.LIMIT_KEY, 500);
        siteSettings().put(AdCheckSettings.REPORT_KEY, 80);
        siteSettings().put(AdCheckSettings.SECRET_KEY, 90);
        siteSettings().put(AdCheckSettings.SKIP_DAYS_KEY, 120);
        siteSettings().put(AdCheckSettings.SKIP_POSTS_KEY, 30);
        siteSettings().put(AdCheckSettings.COMMENTS_KEY, false);
        siteSettings().put(AdCheckSettings.PHOTOS_KEY, false);
        // A writer who was caught writes on in the next test (AdPauseTest turns it on).
        siteSettings().put(AdPauseSettings.ON_KEY, false);
        jdbcTemplate.update("DELETE FROM ad_check_days");
        jdbcTemplate.update("DELETE FROM ad_check_waiting");
        jdbcTemplate.update("DELETE FROM outbox_jobs WHERE kind = 'AD_CHECK'");
        when(ai.configured(any())).thenReturn(true);
        answer(AD);
        clearInvocations(ai);
    }

    protected void answer(String json) {
        doReturn(JsonMapper.builder().build().readTree(json)).when(ai).ask(any(), any(), anyString(), anyList(), anyInt());
    }

    /** Waits for what was queued so far: it is looked at in the background. */
    protected void looked() throws InterruptedException {
        var giveUp = Instant.now().plusSeconds(10);
        while (jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs WHERE kind = 'AD_CHECK'", Integer.class) > 0) {
            assertThat(Instant.now()).as("something still waits").isBefore(giveUp);
            Thread.sleep(20);
        }
    }

    protected List<Map<String, Object>> reports(String target, long id) {
        return jdbcTemplate.queryForList("SELECT id, reporter_id, reason, detail, status, by_ai FROM board_reports "
                + "WHERE target_type = ? AND target_id = ?", target, id);
    }

    protected void askedTimes(int times) {
        verify(ai, times(times)).ask(any(), any(), anyString(), anyList(), anyInt());
    }

    protected int told(String type, String username, long target) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = ? AND user_id = ? AND target_id = ?",
                Integer.class, type, Long.valueOf(userId(username)), target);
    }

    protected int waiting() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ad_check_waiting", Integer.class);
    }
}
