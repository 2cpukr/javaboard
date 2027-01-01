package com.javaboard.security;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.visitor.DailyMark;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * How many requests of the site's pages one member, or one address when not signed in, may make (settings group
 * "스로틀링"), so a script cannot hold the server with its heaviest pages (search): one limit for the whole site, not
 * one per feature. {@link #ALL_KEY} counts every page and data request, {@link #WRITE_KEY} only the ones that change
 * something (POST, PUT, PATCH, DELETE), without the web editor's pictures: a post with thirty of them is thirty
 * requests within a minute, and how many a member may send has a limit of its own ({@code UploadQuota}). Each is
 * "기간 개수" rules, one per line (e.g. "1분 120"), empty for no limit.
 * Going over refuses every counted request of that member or address for {@link #BLOCK_KEY} minutes (0: only until
 * the window that went over ends) with 429 and {@code Retry-After}: a short page for a browser, a problem body
 * otherwise. Going over is recorded once ({@link RateLimitRecorder}, area {@link RateLimitArea#WEB}).
 * <p>
 * {@link #NOT_FOUND_KEY} counts the counted requests that ended in 404: addresses that do not exist are mostly asked
 * for by scanners trying known weak spots ({@code /wp-admin}, {@code /.env}). Going over refuses that member or
 * address the same way and is recorded as {@link RateLimitArea#WEB_NOT_FOUND}.
 * <p>
 * Not counted: files (styles, scripts, banner and icon images, the pictures of a post — a page with twenty pictures is
 * one request), the popup, banner and post-shown reports a browser sends by itself (except a report that asks for the day's
 * {@link DailyMark}, so a script cannot have itself counted as any number of browsers), and the admin area, so a limit
 * never shuts administrators out. The member app and the MCP connector have their own limits ({@code AppRateLimit},
 * {@code McpRateLimit}). Counted in memory per server instance. Tests start without limits
 * ({@code javaboard.web.default-rate-limits=false}).
 */
@Component
public class WebRateLimit implements SiteSettingDefinitions, AppliedLimits {

    public static final String ALL_KEY = "web.rate_limits";
    public static final String WRITE_KEY = "web.write_rate_limits";
    public static final String NOT_FOUND_KEY = "web.not_found_limits";
    public static final String BLOCK_KEY = "web.rate_block_minutes";
    public static final String DEFAULT_ALL = "1분 120\n1시간 3000";
    public static final String DEFAULT_WRITE = "1분 20\n1시간 300";
    public static final String DEFAULT_NOT_FOUND = "1분 20";
    static final int DEFAULT_BLOCK_MINUTES = 5;

    private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");
    /** Files a page loads: site assets, banner, popup, level and site icon images, a post's pictures. */
    private static final Pattern FILES = Pattern.compile("^/(?:site-ui|site-images|popup-images|level-icons"
            + "|site-icons)/.*|^/boards/[^/]+/images/[^/]+$|^/boards/[^/]+/[^/]+/files/[^/]+/image$|^/favicon\\.ico$");
    /** What a browser reports by itself about a popup notice, the banners or the post it showed. */
    private static final Pattern REPORTS = Pattern.compile("^/popups/[^/]+/(?:seen|hidden)$|^/go/(?:seen|link)$"
            + "|^/boards/[^/]+/[^/]+/seen$");
    /** The ones of them that are given a {@link DailyMark} when they come without one. */
    private static final Pattern MARKED_REPORTS = Pattern.compile("^/popups/.*|^/go/(?:seen|link)$");
    /** Where the web editor sends the pictures of a post. */
    private static final Pattern PICTURES_SENT = Pattern.compile("^/boards/[^/]+/images$");

    private final String defaultAll;
    private final String defaultWrite;
    private final String defaultNotFound;
    private final RateLimiter limiter;
    private final RateLimiter.Limit all;
    private final RateLimiter.Limit write;
    private final RateLimiter.Limit notFound;
    private final SecurityProblemWriter problems;
    private final RateLimitRecorder recorder;
    private final DailyMark marks;

    @Autowired
    public WebRateLimit(SettingCache cache, SecurityProblemWriter problems, RateLimitRecorder recorder, DailyMark marks,
                        @Value("${javaboard.web.default-rate-limits:true}") boolean defaultLimits) {
        this(cache, problems, recorder, marks, defaultLimits ? DEFAULT_ALL : "", defaultLimits ? DEFAULT_WRITE : "",
                defaultLimits ? DEFAULT_NOT_FOUND : "", Clock.systemUTC());
    }

    WebRateLimit(SettingCache cache, SecurityProblemWriter problems, RateLimitRecorder recorder, DailyMark marks,
                 String defaultAll, String defaultWrite, String defaultNotFound, Clock clock) {
        this.recorder = recorder;
        this.marks = marks;
        this.defaultAll = defaultAll;
        this.defaultWrite = defaultWrite;
        this.defaultNotFound = defaultNotFound;
        this.problems = problems;
        this.limiter = new RateLimiter(cache, BLOCK_KEY, DEFAULT_BLOCK_MINUTES, clock);
        this.all = limiter.limit(ALL_KEY, defaultAll);
        this.write = limiter.limit(WRITE_KEY, defaultWrite);
        this.notFound = limiter.limit(NOT_FOUND_KEY, defaultNotFound);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                RateLimiter.rulesSetting(ALL_KEY, defaultAll, "웹 스로틀링(기간마다 횟수, 예: 1분 120번): 로그인한 회원은 계정마다, 아니면 IP마다 사이트 화면 요청을 셉니다(CSS·스크립트·사진 파일과 관리자 화면은 세지 않음). 비우면 제한 없음"),
                RateLimiter.rulesSetting(WRITE_KEY, defaultWrite, "웹 쓰기 스로틀링(기간마다 횟수, 예: 1분 20번): 글·댓글·쪽지·추천·로그인처럼 무언가 보내는 요청만 셉니다(웹편집기 사진은 빼고: 하루 업로드 한도가 셈). 비우면 제한 없음"),
                RateLimiter.rulesSetting(NOT_FOUND_KEY, defaultNotFound, "없는 주소(404) 스로틀링(기간마다 횟수, 예: 1분 20번): 없는 주소를 훑는 봇을 막습니다. 404로 끝난 사이트 요청만 세고, 넘으면 'web.rate_block_minutes'분 동안 그 회원(또는 IP)의 사이트 요청을 거절합니다. 비우면 제한 없음"),
                RateLimiter.blockSetting(BLOCK_KEY, DEFAULT_BLOCK_MINUTES,
                        "웹 스로틀링 조건을 넘으면 막는 시간(분, 0~1440): 그동안 그 회원(또는 IP)의 사이트 요청을 거절합니다. 0이면 넘은 기간이 끝날 때까지만"));
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        var outcome = limiter.outcome("사이트 요청");
        return List.of(
                AppliedLimit.throttle(10, RateLimitArea.WEB.label(), "모든 요청(사진 같은 파일과 관리자 화면은 빼고)",
                        AppliedLimit.PER_MEMBER_OR_ADDRESS, all.texts(), outcome, ALL_KEY),
                AppliedLimit.throttle(11, RateLimitArea.WEB.label(), "쓰기 요청(글·댓글·쪽지·추천·로그인, 웹편집기 사진은 빼고)",
                        AppliedLimit.PER_MEMBER_OR_ADDRESS, write.texts(), outcome, WRITE_KEY),
                AppliedLimit.throttle(12, RateLimitArea.WEB_NOT_FOUND.label(), "없는 주소를 연 요청",
                        AppliedLimit.PER_MEMBER_OR_ADDRESS, notFound.texts(), outcome, NOT_FOUND_KEY));
    }

    /** Whether the request is counted: not a file, a popup report or the admin area. */
    static boolean counts(String method, String path) {
        if (AdminArea.contains(path)) {
            return false;
        }
        return READS.contains(method) ? !FILES.matcher(path).matches() : !REPORTS.matcher(path).matches();
    }

    /** Whether the request, a counted one, is counted as writing too. */
    static boolean writes(String method, String path) {
        return !READS.contains(method) && !PICTURES_SENT.matcher(path).matches() && !REPORTS.matcher(path).matches();
    }

    /** A report without today's mark: it gets one, so it is counted like a page. A browser sends one or two a day. */
    private boolean asksForMark(HttpServletRequest request, String path) {
        return "POST".equals(request.getMethod()) && REPORTS.matcher(path).matches() && MARKED_REPORTS.matcher(path).matches()
                && marks.of(request).isEmpty();
    }

    /** Runs once the session's account is known, so a signed-in member is counted by account. */
    public OncePerRequestFilter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                var path = AdminArea.path(request);
                return !counts(request.getMethod(), path) && !asksForMark(request, path);
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                var member = RateLimiter.signedInMember();
                var refused = check(member, request.getRemoteAddr(), writes(request.getMethod(), AdminArea.path(request)));
                if (refused.isEmpty()) {
                    chain.doFilter(request, response);
                    if (response.getStatus() == HttpServletResponse.SC_NOT_FOUND) {
                        missed(member, request.getRemoteAddr()).ifPresent(over ->
                                recorder.wentOver(RateLimitArea.WEB_NOT_FOUND, request.getRemoteAddr(), member, over.retryAfter(), over.alerts()));
                    }
                    return;
                }
                if (refused.get().started()) {
                    recorder.wentOver(RateLimitArea.WEB, request.getRemoteAddr(), member, refused.get().retryAfter(),
                            refused.get().alerts());
                }
                recorder.refused(RateLimitArea.WEB, request.getRemoteAddr(), member);
                var accept = request.getHeader(HttpHeaders.ACCEPT);
                if (accept != null && accept.contains("text/html")) {
                    response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(RateLimiter.seconds(refused.get().retryAfter())));
                    RefusalPage.TOO_MANY.send(response);
                } else {
                    RateLimiter.refuse(request, response, problems, refused.get().retryAfter());
                }
            }
        };
    }

    /** Counts one request of the member, or of the address when not signed in; the refusal when it is over a limit. */
    Optional<RateLimiter.Refusal> check(Long member, String address, boolean changes) {
        var client = client(member, address);
        var struckOut = limiter.struckOut(client, notFound);
        if (struckOut.isPresent()) {
            return Optional.of(new RateLimiter.Refusal(struckOut.get(), false, false));
        }
        return limiter.refusal(client, changes ? List.of(all, write) : List.of(all));
    }

    /** Counts one request that ended in 404; the refusal of the member or address when this one took it over the limit. */
    Optional<RateLimiter.Refusal> missed(Long member, String address) {
        return limiter.strike(client(member, address), notFound);
    }

    private static String client(Long member, String address) {
        return member == null ? "ip:" + address : "member:" + member;
    }
}
