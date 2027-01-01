package com.javaboard.service.presence;

import com.javaboard.security.SignedInMember;
import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.service.member.signin.UserAgentSummary;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.visitor.VisitorAgent;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerMapping;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who opened a site page, or used the member app, within the current visitors window, for the administrators' 현재 접속자 list: members, guests
 * (one per IP address and browser) and robots, each with the kind of screen they were last on
 * ({@link SiteScreens}, never the address) and a short browser name. A guest's and a robot's IP address is kept whole for
 * the list's "개인정보 보기" (user decision 2027-01-02; a member's is not kept), so whatever shows it masks it first. Kept in
 * this server's memory only (no query, no write; empty after a restart, and with several servers each knows its own
 * visitors) and forgotten once outside the window. The sidebar's count and the daily peak stay with {@link CurrentVisitors}.
 */
@Component
public class LiveVisitors {

    static final int MAX_REMEMBERED = 100_000;

    /**
     * One visitor's last page; {@code row} stays the same while they are remembered ({@link VisitorRows}). A member has
     * no {@code ipAddress}, a guest no {@code userId}.
     */
    public record Visitor(long row, Long userId, boolean robot, String screen, String browser, String ipAddress, Instant at) {
    }

    private final CurrentVisitors visitors;
    private final VisitorRows rows;
    /** By member id, or a hash of the IP address and User-Agent. */
    private final Map<Object, Visitor> seen = new ConcurrentHashMap<>();

    public LiveVisitors(CurrentVisitors visitors, VisitorRows rows) {
        this.visitors = visitors;
        this.rows = rows;
    }

    /** Remembers the visitor of a page they opened (not what a page's scripts load). */
    public void visit(HttpServletRequest request, Authentication authentication) {
        if (!opensPage(request)) {
            return;
        }
        var userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        boolean robot = VisitorAgent.isRobot(userAgent);
        if (robot && fromThisServer(request)) {
            return;
        }
        var userId = userId(authentication);
        Object key = userId != null ? userId : VisitorIdentity.guestKey(request);
        var before = seen.get(key);
        // A guest's key holds the browser, so only a member's can have changed.
        boolean same = before != null && userId == null;
        remember(key, before, new Visitor(row(before), userId, robot, SiteScreens.name(pattern(request)),
                same ? before.browser() : robot ? VisitorAgent.robotName(userAgent) : UserAgentSummary.of(userAgent),
                address(userId, request), Instant.now()));
    }

    /**
     * Remembers someone using the member app. A request that opens no screen (a count, an image, sending something)
     * leaves them on the screen they were on.
     */
    public void visitApp(HttpServletRequest request, Authentication authentication, AppPlatform platform) {
        var userId = userId(authentication);
        Object key = userId != null ? userId : VisitorIdentity.guestKey(request);
        var before = seen.get(key);
        var opened = AppScreen.opened(request);
        var screen = opened != null ? opened.label() : before != null ? before.screen() : SiteScreens.OTHER;
        remember(key, before, new Visitor(row(before), userId, false, screen, platform.appName(),
                address(userId, request), Instant.now()));
    }

    private long row(Visitor before) {
        return before != null ? before.row() : rows.next();
    }

    /** The list names a member by nickname, so their address is not kept. */
    private static String address(Long userId, HttpServletRequest request) {
        return userId == null ? request.getRemoteAddr() : null;
    }

    private void remember(Object key, Visitor before, Visitor now) {
        if (before != null || seen.size() < MAX_REMEMBERED) {
            seen.put(key, now);
        }
    }

    private static Long userId(Authentication authentication) {
        return SignedInMember.id(authentication).orElse(null);
    }

    private static String pattern(HttpServletRequest request) {
        return String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
    }

    /** Everyone within the window. */
    public List<Visitor> now() {
        var since = Instant.now().minus(visitors.window());
        return seen.values().stream().filter(visitor -> visitor.at().isAfter(since)).toList();
    }

    @JobLabel("지난 현재 접속자 목록 지우기")
    @Scheduled(fixedDelayString = "${javaboard.presence.cleanup-interval:60s}")
    public void forgetOld() {
        var before = Instant.now().minus(visitors.window());
        seen.values().removeIf(visitor -> visitor.at().isBefore(before));
    }

    /** The site opening its own pages: the warm-up after a start, and the scripts that look whether it is up. */
    private static boolean fromThisServer(HttpServletRequest request) {
        return request.getRemoteAddr().equals(request.getLocalAddr());
    }

    /** Browsers say what a request is for; one that does not say counts as a page. */
    private static boolean opensPage(HttpServletRequest request) {
        var purpose = request.getHeader("Sec-Fetch-Dest");
        return "GET".equals(request.getMethod()) && (purpose == null || "document".equals(purpose));
    }
}
