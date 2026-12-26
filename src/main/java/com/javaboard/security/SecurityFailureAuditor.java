package com.javaboard.security;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.errorlog.NotFoundCounter;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

@Component
public class SecurityFailureAuditor implements AppliedLimits {

    private static final Logger log = LoggerFactory.getLogger(SecurityFailureAuditor.class);
    private static final int MAX_USER_AGENT_LENGTH = 512;

    private static final int MAX_TRACKED_ADDRESSES = 10_000;
    /** Longer than any username; a longer typed name is not looked up. */
    private static final int MAX_USERNAME_LENGTH = 100;

    private final AuditRecorder auditRecorder;
    private final UserRepository users;
    private final int maxRecordsPerIpPerMinute;
    private final RateLimitRecorder rateLimits;
    private final SecurityCooldown cooldown;
    private final NotFoundCounter refused;
    private final WindowedCounter recordsByIp;

    /**
     * @param maxRecordsPerIpPerMinute failure records kept per client address per minute; anything beyond is only
     *                                 counted in the application log, so anonymous floods cannot fill the audit table
     */
    public SecurityFailureAuditor(AuditRecorder auditRecorder, UserRepository users, RateLimitRecorder rateLimits,
                                  SecurityCooldown cooldown, NotFoundCounter refused,
                                  @Value("${javaboard.security.audit.max-failures-per-ip-per-minute:30}") int maxRecordsPerIpPerMinute) {
        this.rateLimits = rateLimits;
        this.cooldown = cooldown;
        this.refused = refused;
        this.auditRecorder = auditRecorder;
        this.users = users;
        this.maxRecordsPerIpPerMinute = maxRecordsPerIpPerMinute;
        this.recordsByIp = new WindowedCounter(Duration.ofMinutes(1), MAX_TRACKED_ADDRESSES, Clock.systemUTC());
    }

    public AuthenticationEntryPoint entryPoint(AuthenticationEntryPoint delegate) {
        return (request, response, exception) -> {
            if (exception instanceof InsufficientAuthenticationException) {
                record(request, AuditAction.ACCESS_DENIED, auditPath(request), "AUTHENTICATION_REQUIRED");
            } else {
                record(request, AuditAction.LOGIN_FAILURE, auditPath(request), authenticationReason(exception));
            }
            delegate.commence(request, response, exception);
        };
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        int minutes = cooldown.minutes();
        return List.of(AppliedLimit.throttle(40, RateLimitArea.SECURITY_LOG.label(), "로그인 실패, 권한 없는 접근, 잘못된 링크, 봇 확인 실패",
                AppliedLimit.PER_ADDRESS, AppliedLimit.most("1분", maxRecordsPerIpPerMinute, "번"),
                minutes == 0 ? "막지 않고 기록만 멈춤" : minutes + "분 동안 모든 요청 거절(관리자 화면은 빼고)",
                SecurityCooldown.MINUTES_KEY));
    }

    /**
     * Records a refused sign-in on the login page at {@code loginPage} (a fixed path), naming the account of the typed
     * username when there is one, then hands over.
     */
    public AuthenticationFailureHandler formLogin(String loginPage, AuthenticationFailureHandler delegate) {
        return (request, response, exception) -> {
            signInFailure(request, loginPage, exception, request.getParameter("username"));
            delegate.onAuthenticationFailure(request, response, exception);
        };
    }

    /**
     * Records a refused username/password sign-in at {@code path} (a fixed path), naming the account of
     * {@code username} when there is one (looked up only when the record is kept).
     */
    public void signInFailure(HttpServletRequest request, String path, AuthenticationException exception, String username) {
        record(AuditAction.LOGIN_FAILURE, path, authenticationReason(exception), request.getRemoteAddr(),
                userAgent(request), () -> accountOf(username));
    }

    private Long accountOf(String username) {
        if (username == null || username.isBlank() || username.length() > MAX_USERNAME_LENGTH) {
            return null;
        }
        return users.findIdByUsername(username.strip()).orElse(null);
    }

    public AccessDeniedHandler accessDenied(AccessDeniedHandler delegate) {
        return (request, response, exception) -> {
            String reason = exception instanceof CsrfException ? "CSRF_REJECTED" : "INSUFFICIENT_PRIVILEGE";
            record(request, AuditAction.ACCESS_DENIED, auditPath(request), reason);
            // An outdated form is not a page the account may not open.
            if (!(exception instanceof CsrfException)) {
                refused.countForbidden(request);
            }
            delegate.handle(request, response, exception);
        };
    }

    private void record(HttpServletRequest request, AuditAction action, String path, String reason) {
        record(action, path, reason, request.getRemoteAddr(), userAgent(request), () -> null);
    }

    /**
     * Records a failed password or code check made outside the login form (e.g. confirming an SNS link with the
     * existing account's password) on the account {@code userId}, under the same per-address cap. {@code path} must
     * be a fixed path, never the raw request.
     */
    public void recordLoginFailure(String path, String reason, String ipAddress, String userAgent, Long userId) {
        record(AuditAction.LOGIN_FAILURE, path, reason, ipAddress, userAgent, () -> userId);
    }

    /**
     * Records a refused check made outside the security chains (a mailing's link, the bot challenge) under the same
     * per-address cap, so a flood of them cannot fill the security log. {@code path} must be a fixed path, never the
     * raw request.
     */
    public void recordFailure(AuditAction action, String path, String reason, String ipAddress, String userAgent) {
        record(action, path, reason, ipAddress, userAgent, () -> null);
    }

    private void record(AuditAction action, String path, String reason, String ipAddress, String userAgent,
                        Supplier<Long> account) {
        int recent = recordsByIp.increment(ipAddress);
        if (recent > maxRecordsPerIpPerMinute) {
            if (recent == maxRecordsPerIpPerMinute + 1) {
                log.warn("Too many security failures from {}; not auditing more of them for the rest of the minute",
                        ipAddress);
                rateLimits.wentOver(RateLimitArea.SECURITY_LOG, ipAddress, null, Duration.ofMinutes(cooldown.minutes()));
                cooldown.start(ipAddress);
            }
            return;
        }
        try {
            auditRecorder.recordSecurityFailure(action, path, reason, ipAddress, userAgent, account.get());
        } catch (RuntimeException exception) {
            // Preserve the security response even if the audit store is unavailable.
            log.error("Security failure audit could not be saved: action={}, reason={}", action, reason);
        }
    }

    /** The User-Agent header, cut to a safe length and without control characters, for the audit log. */
    public static String userAgent(HttpServletRequest request) {
        String userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        if (userAgent == null) {
            return null;
        }
        int[] codePoints = userAgent.codePoints().limit(MAX_USER_AGENT_LENGTH)
                .filter(codePoint -> !Character.isISOControl(codePoint))
                .toArray();
        return new String(codePoints, 0, codePoints.length);
    }

    private static String authenticationReason(AuthenticationException exception) {
        return switch (exception) {
            case BadCredentialsException _, UsernameNotFoundException _ -> "BAD_CREDENTIALS";
            case DisabledException _ -> "ACCOUNT_DISABLED";
            case LockedException _ -> "ACCOUNT_LOCKED";
            default -> "AUTHENTICATION_FAILED";
        };
    }

    private static String auditPath(HttpServletRequest request) {
        // Do not persist raw paths or query strings, which can contain user-supplied secrets.
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return switch (path) {
            case "/api/admin/settings" -> "/api/admin/settings";
            case "/admin/settings" -> "/admin/settings";
            case "/login" -> "/login";
            case "/admin/login" -> "/admin/login";
            default -> {
                if (path.startsWith("/api/")) {
                    yield "/api/**";
                }
                yield path.startsWith("/admin/") ? "/admin/**" : "/**";
            }
        };
    }
}
