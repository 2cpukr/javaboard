package com.javaboard.security.social;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class SocialSessionTest {

    private static final SocialProfile PROFILE = new SocialProfile("naver", "1001", "wait@example.com", "기다림");

    @Test
    void aLongWaitKeepsTheSessionAsLongAndClearingGivesBackItsOwnIdleTime() {
        var request = new MockHttpServletRequest();
        request.getSession(true).setMaxInactiveInterval(1800);

        SocialSession.hold(request, PROFILE, Duration.ofMinutes(60));
        assertThat(SocialSession.pending(request)).contains(PROFILE);
        assertThat(request.getSession().getMaxInactiveInterval()).isEqualTo(3600);

        // Holding again (another SNS answer) still remembers the session's own idle time.
        SocialSession.hold(request, PROFILE, Duration.ofMinutes(90));
        assertThat(request.getSession().getMaxInactiveInterval()).isEqualTo(5400);

        SocialSession.clearPending(request);
        assertThat(SocialSession.pending(request)).isEmpty();
        assertThat(request.getSession().getMaxInactiveInterval()).isEqualTo(1800);
    }

    @Test
    void aShortWaitLeavesTheSessionAloneAndRunsOut() {
        var request = new MockHttpServletRequest();
        request.getSession(true).setMaxInactiveInterval(1800);

        SocialSession.hold(request, PROFILE, Duration.ofMinutes(5));
        assertThat(request.getSession().getMaxInactiveInterval()).isEqualTo(1800);

        SocialSession.hold(request, PROFILE, Duration.ZERO);
        assertThat(SocialSession.pending(request)).isEmpty();
    }
}
