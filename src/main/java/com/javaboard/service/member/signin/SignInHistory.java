package com.javaboard.service.member.signin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.repository.audit.SignInRecord;
import com.javaboard.security.app.AppSignIn;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.service.member.SocialLinkConfirmService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 로그인 기록 on the member's pages: their latest sign-ins and the failed attempts made on their account (a wrong
 * password or OTP code, a locked account), from the security log. 내 정보 shows the {@link #latest}, one indexed query
 * for the last {@link #DAYS} days that reads only the shown columns. The full list ({@code /my/sign-ins}, app
 * {@code GET /api/v1/me/sign-ins}) shows all of those days, {@link #PAGE_SIZE} a page; it counts only when the page is
 * not the first or is full.
 */
@Service
public class SignInHistory {

    static final int DAYS = 90;
    public static final int PAGE_SIZE = 20;

    /**
     * Where a refresh token of the app (or an AI app) used before was sent, and why it was refused
     * ({@code AppSessionService}), in the security log.
     */
    public static final String APP_REFRESH = "/api/v1/auth/refresh";
    public static final String MCP_REFRESH = "/oauth/token";
    public static final String REFRESH_REUSED = "REFRESH_TOKEN_REUSED";

    private static final List<String> ACTIONS = List.of(AuditAction.LOGIN_SUCCESS.name(),
            AuditAction.ADMIN_LOGIN_SUCCESS.name(), AuditAction.SOCIAL_LOGIN_SUCCESS.name(),
            AuditAction.LOGIN_FAILURE.name());

    private static final Map<String, String> REASONS = Map.of(
            "BAD_CREDENTIALS", "비밀번호가 틀림",
            "ACCOUNT_LOCKED", "로그인 막힘",
            "ACCOUNT_DISABLED", "쓸 수 없는 계정",
            "OTP_INVALID", "OTP 코드가 틀림",
            REFRESH_REUSED, "로그인이 두 곳에서 쓰여 끊음");

    /** Where a failed attempt was made, by its recorded path; see also {@link #confirming}. */
    private static final Map<String, String> PLACES = Map.of(
            "/login", "아이디·비밀번호",
            "/admin/login", "관리자 로그인",
            AppSignIn.PATH, "앱",
            APP_REFRESH, "앱",
            MCP_REFRESH, "AI 앱",
            SocialLinkConfirmService.PATH, "SNS 연결 확인",
            SocialLinkConfirmService.APP_PATH, "SNS 연결 확인");

    public record Entry(String time, boolean success, String method, String result, String ipAddress, String browser) {
    }

    private final SecurityAuditLogRepository logs;
    private final DisplayTime displayTime;
    private final SocialProviders providers;

    public SignInHistory(SecurityAuditLogRepository logs, DisplayTime displayTime, SocialProviders providers) {
        this.logs = logs;
        this.displayTime = displayTime;
        this.providers = providers;
    }

    @Transactional(readOnly = true)
    public Optional<Entry> latest(Long userId) {
        var since = Instant.now().minus(Duration.ofDays(DAYS));
        return logs.findSignIns(userId, since, ACTIONS, Limit.of(1)).stream().map(this::entry).findFirst();
    }

    /** One page (from 1) of the last {@link #DAYS} days, newest first. */
    @Transactional(readOnly = true)
    public Page<Entry> page(Long userId, int page) {
        var since = Instant.now().minus(Duration.ofDays(DAYS));
        var request = PageRequest.of(PageNavigation.index(page), PAGE_SIZE);
        var rows = logs.findSignInPage(userId, since, ACTIONS, request).stream().map(this::entry).toList();
        long total = request.getPageNumber() == 0 && rows.size() < PAGE_SIZE ? rows.size()
                : logs.countSignIns(userId, since, ACTIONS);
        return new PageImpl<>(rows, request, total);
    }

    private Entry entry(SignInRecord row) {
        String result = row.success() ? "성공" : "실패 · " + REASONS.getOrDefault(row.detail(), "로그인 거부");
        return new Entry(displayTime.format(row.createdAt()), row.success(), method(row), result, row.ipAddress(),
                UserAgentSummary.of(row.userAgent()));
    }

    private String method(SignInRecord row) {
        String detail = row.detail() == null ? "" : row.detail();
        if (AuditAction.SOCIAL_LOGIN_SUCCESS.name().equals(row.action())) {
            String provider = value(detail, "provider");
            String name = provider == null ? "SNS" : "SNS(" + providers.label(provider) + ")";
            return detail.contains("client=app") ? name + " · 앱" : name;
        }
        if (row.success()) {
            if (detail.contains("client=app")) {
                return "앱";
            }
            return AuditAction.ADMIN_LOGIN_SUCCESS.name().equals(row.action()) ? "관리자 로그인" : "아이디·비밀번호";
        }
        String path = row.path() == null ? "" : row.path();
        if (path.endsWith("/otp")) {
            return "OTP";
        }
        return confirming(path) ? "본인 확인" : PLACES.getOrDefault(path, "로그인");
    }

    /** The password was asked again while signed in (내 정보, 회원 탈퇴 and the same in the app), not to sign in. */
    private static boolean confirming(String path) {
        return path.startsWith("/my/") || path.startsWith("/api/v1/me/");
    }

    /** {@code key=value} out of a detail such as {@code provider=naver, client=app}. */
    private static String value(String detail, String key) {
        for (String part : detail.split(",")) {
            var pair = part.strip().split("=", 2);
            if (pair.length == 2 && pair[0].equals(key)) {
                return pair[1];
            }
        }
        return null;
    }
}
