package com.javaboard.security;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.ratelimit.RequestSender;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.block.BlockedAddresses;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The cooling time after too many security failures: 429 outside the admin area for the minutes set, then over. */
class SecurityCooldownTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-19T10:00:00Z"));
    private final SiteSettingRepository settings = mock(SiteSettingRepository.class);
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };

    @Test
    void anAddressCoolsDownForTheMinutesSetOutsideTheAdminArea() throws Exception {
        when(settings.findById(any())).thenReturn(Optional.empty());
        var cooldown = new SecurityCooldown(new SettingCache(settings, Duration.ZERO), clock);
        var blocked = mock(BlockedAddresses.class);
        var recorder = mock(RateLimitRecorder.class);
        var filter = new IpBlockFilter(blocked, cooldown, recorder);

        cooldown.start("203.0.113.20");
        var refused = run(filter, "/boards/free", "203.0.113.20");
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("600");
        assertThat(run(filter, "/boards/free", "203.0.113.21").getStatus()).isEqualTo(200);
        verify(recorder).refused(RateLimitArea.SECURITY_LOG, "203.0.113.20", null, new RequestSender(null, "/boards/free"));
        assertThat(run(filter, "/admin/login", "203.0.113.20").getStatus()).as("admins are never shut out").isEqualTo(200);

        now.set(now.get().plus(Duration.ofMinutes(10)));
        assertThat(run(filter, "/boards/free", "203.0.113.20").getStatus()).isEqualTo(200);
    }

    @Test
    void zeroMinutesTurnsItOff() {
        var setting = new com.javaboard.domain.settings.SiteSetting(SecurityCooldown.MINUTES_KEY, "0", "NUMBER", null);
        when(settings.findById(SecurityCooldown.MINUTES_KEY)).thenReturn(Optional.of(setting));
        var cooldown = new SecurityCooldown(new SettingCache(settings, Duration.ZERO), clock);
        cooldown.start("203.0.113.22");
        assertThat(cooldown.remaining("203.0.113.22")).isEmpty();
    }

    private static MockHttpServletResponse run(IpBlockFilter filter, String path, String address) throws Exception {
        var request = new MockHttpServletRequest("GET", path);
        request.setRequestURI(path);
        request.setRemoteAddr(address);
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
