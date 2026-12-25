package com.javaboard.security;

import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SecurityFailureAuditorTest {

    private final AuditRecorder auditService = mock(AuditRecorder.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SecurityCooldown cooldown = mock(SecurityCooldown.class);
    private final SecurityFailureAuditor auditor = new SecurityFailureAuditor(auditService, users, org.mockito.Mockito.mock(com.javaboard.service.ratelimit.RateLimitRecorder.class), cooldown,
            org.mockito.Mockito.mock(com.javaboard.service.errorlog.NotFoundCounter.class), 2);

    @Test
    void floodsFromOneAddressAreAuditedOnlyUpToTheLimit() throws Exception {
        var entryPoint = auditor.entryPoint((request, response, exception) -> response.setStatus(401));
        for (int i = 0; i < 5; i++) {
            entryPoint.commence(request("203.0.113.7"), new MockHttpServletResponse(),
                    new InsufficientAuthenticationException("anonymous"));
        }
        entryPoint.commence(request("203.0.113.8"), new MockHttpServletResponse(),
                new InsufficientAuthenticationException("anonymous"));

        verify(auditService, times(2)).recordSecurityFailure(any(), any(), any(), eq("203.0.113.7"), any(), any());
        verify(auditService, times(1)).recordSecurityFailure(any(), any(), any(), eq("203.0.113.8"), any(), any());
        // Going over the cap starts the address's cooling time, once.
        verify(cooldown, times(1)).start("203.0.113.7");
        verify(cooldown, never()).start("203.0.113.8");
    }

    /** A failed sign-in names the typed username's account, looked up only while failures are still recorded. */
    @Test
    void aFailedSignInNamesTheAccountButFloodsDoNotLookItUp() throws Exception {
        when(users.findIdByUsername("member01")).thenReturn(Optional.of(42L));
        var handler = auditor.formLogin("/login", (request, response, exception) -> { });
        for (int i = 0; i < 5; i++) {
            var request = request("203.0.113.9");
            request.setParameter("username", "member01");
            handler.onAuthenticationFailure(request, new MockHttpServletResponse(), new BadCredentialsException("bad"));
        }

        verify(auditService, times(2)).recordSecurityFailure(any(), eq("/login"), eq("BAD_CREDENTIALS"),
                eq("203.0.113.9"), any(), eq(42L));
        verify(users, times(2)).findIdByUsername("member01");
    }

    private static MockHttpServletRequest request(String ipAddress) {
        var request = new MockHttpServletRequest("GET", "/admin/dashboard");
        request.setRemoteAddr(ipAddress);
        return request;
    }
}
