package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitArea;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** An alert says what was done already and whether anything is left to do. */
class RateLimitAlertTextTest {

    private static final Duration FIVE_MINUTES = Duration.ofMinutes(5);

    @Test
    void onceIsNothingToDo() {
        assertThat(RateLimitAlertText.title(RateLimitArea.WEB, FIVE_MINUTES)).isEqualTo("너무 많이 요청한 IP를 5분 동안 막았습니다");
        assertThat(RateLimitAlertText.message(RateLimitArea.WEB, FIVE_MINUTES, 1, 1))
                .isEqualTo("IP 1개. 저절로 풀리니 지금 할 일은 없습니다.");
        assertThat(RateLimitAlertText.message(RateLimitArea.WEB, FIVE_MINUTES, 3, 1)).startsWith("IP 3개, 각각 한 번. ");
    }

    @Test
    void anAddressThatComesBackIsWorthBlocking() {
        assertThat(RateLimitAlertText.message(RateLimitArea.WEB, FIVE_MINUTES, 1, 3))
                .isEqualTo("IP 1개, 24시간 동안 3번째. 저절로 풀립니다. 되풀이되니 차단을 살펴보세요.");
        assertThat(RateLimitAlertText.message(RateLimitArea.WEB, FIVE_MINUTES, 4, 6)).startsWith("IP 4개, 24시간 동안 많게는 6번째. ");
    }

    @Test
    void whatIsNotRefusedIsNotCalledSo() {
        assertThat(RateLimitAlertText.title(RateLimitArea.SECURITY_LOG, Duration.ZERO)).isEqualTo("보안 실패가 많은 IP가 있습니다");
        assertThat(RateLimitAlertText.message(RateLimitArea.SECURITY_LOG, Duration.ZERO, 1, 1)).contains("막지 않고 기록만 했습니다.");
        assertThat(RateLimitAlertText.title(RateLimitArea.SIGN_IN, FIVE_MINUTES)).isEqualTo("로그인 실패가 많은 IP의 로그인을 5분 동안 막았습니다");
        assertThat(RateLimitAlertText.title(RateLimitArea.WEB, Duration.ofSeconds(37))).isEqualTo("너무 많이 요청한 IP를 잠시 막았습니다");
    }
}
