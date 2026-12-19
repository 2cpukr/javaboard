package com.javaboard.security.app;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.security.RateLimiter;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.security.SecurityProblemWriter;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * How many member app requests ({@code /api/v1/**}) one member, or one address when not signed in, may make (settings
 * group "앱"), so an app driven by a script cannot flood the server: {@link #ALL_KEY} counts every request,
 * {@link #WRITE_KEY} only the ones that change something (POST, PUT, PATCH, DELETE); each is "기간 개수" rules, one per
 * line (e.g. "1분 120"), empty for no limit. Going over refuses every request of that member or address for
 * {@link #BLOCK_KEY} minutes (0: only until the window that went over ends) with 429, {@code Retry-After} and
 * {@code retryAfterSeconds}. Signed-in members are counted by account, not address, since many phones share one
 * mobile network address. Counted in memory per server instance, like the sign-in limits. The app information
 * ({@link AppGate#INFO}) is not counted. Tests start without limits ({@code javaboard.app.default-rate-limits=false}).
 */
@Component
public class AppRateLimit implements SiteSettingDefinitions {

    public static final String ALL_KEY = "app.rate_limits";
    public static final String WRITE_KEY = "app.write_rate_limits";
    public static final String BLOCK_KEY = "app.rate_block_minutes";
    public static final String DEFAULT_ALL = "1분 120\n1시간 3000";
    public static final String DEFAULT_WRITE = "1분 20\n1시간 300";
    static final int DEFAULT_BLOCK_MINUTES = 5;

    private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");

    private final String defaultAll;
    private final String defaultWrite;
    private final RateLimiter limiter;
    private final RateLimiter.Limit all;
    private final RateLimiter.Limit write;
    private final SecurityProblemWriter problems;
    private final RateLimitRecorder recorder;

    @Autowired
    public AppRateLimit(SiteSettingRepository repository, SecurityProblemWriter problems, RateLimitRecorder recorder,
                        @Value("${javaboard.app.default-rate-limits:true}") boolean defaultLimits,
                        @Value("${javaboard.app.settings-cache-ttl:30s}") Duration cacheTtl) {
        this(repository, problems, recorder, defaultLimits ? DEFAULT_ALL : "", defaultLimits ? DEFAULT_WRITE : "",
                cacheTtl, Clock.systemUTC());
    }

    AppRateLimit(SiteSettingRepository repository, SecurityProblemWriter problems, RateLimitRecorder recorder,
                 String defaultAll, String defaultWrite, Duration cacheTtl, Clock clock) {
        this.recorder = recorder;
        this.defaultAll = defaultAll;
        this.defaultWrite = defaultWrite;
        this.problems = problems;
        this.limiter = new RateLimiter(repository, BLOCK_KEY, DEFAULT_BLOCK_MINUTES, cacheTtl, clock);
        this.all = limiter.limit(ALL_KEY, defaultAll);
        this.write = limiter.limit(WRITE_KEY, defaultWrite);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                RateLimiter.rulesSetting(ALL_KEY, defaultAll, "앱 요청 한도(한 줄에 '기간 개수', 예: 1분 120): 로그인한 회원은 계정마다, 아니면 IP마다 모든 앱 요청을 셉니다. 비우면 제한 없음"),
                RateLimiter.rulesSetting(WRITE_KEY, defaultWrite, "앱 쓰기 요청 한도(한 줄에 '기간 개수', 예: 1분 20): 글·댓글·쪽지·추천·가입처럼 무언가 바꾸는 요청만 셉니다. 비우면 제한 없음"),
                RateLimiter.blockSetting(BLOCK_KEY, DEFAULT_BLOCK_MINUTES,
                        "앱 요청 한도를 넘으면 막는 시간(분, 0~1440): 그동안 그 회원(또는 IP)의 모든 앱 요청을 거절합니다. 0이면 넘은 기간이 끝날 때까지만"));
    }

    /** Runs after the token check, so a signed-in member is counted by account. */
    public OncePerRequestFilter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return AppGate.INFO.equals(request.getRequestURI().substring(request.getContextPath().length()));
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                var member = member();
                var client = member == null ? "ip:" + request.getRemoteAddr() : "member:" + member;
                var refused = limiter.refusal(client, limits(!READS.contains(request.getMethod())));
                if (refused.isPresent()) {
                    if (refused.get().started()) {
                        recorder.wentOver(RateLimitArea.APP, request.getRemoteAddr(), member);
                    }
                    RateLimiter.refuse(request, response, problems, refused.get().retryAfter());
                    return;
                }
                chain.doFilter(request, response);
            }
        };
    }

    /** Counts one request of the client; how long it must wait when refused. */
    Optional<Duration> check(String client, boolean changes) {
        return limiter.check(client, limits(changes));
    }

    private List<RateLimiter.Limit> limits(boolean changes) {
        return changes ? List.of(all, write) : List.of(all);
    }

    /** The signed-in member's id (counted by account), otherwise null (counted by address). */
    private static Long member() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) {
            return principal.getUserId();
        }
        return null;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        limiter.onSaved(event.key());
    }
}
