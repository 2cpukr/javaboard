package com.javaboard.security.app;

import com.javaboard.exception.ProblemCode;
import com.javaboard.security.SecurityProblemWriter;
import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.service.app.AppSettings;
import com.javaboard.service.app.AppVersion;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/**
 * Turns the member app away before anything else while administrators say so (settings group "앱"): during
 * maintenance every app request but the app information ({@link #INFO}) gets 503 with the notice
 * ({@code maintenance: true}); an app older than its platform's minimum version, as it says in {@link #VERSION_HEADER} and
 * {@link #PLATFORM_HEADER}, gets 426 ({@code updateRequired: true}) with the store links, so it can only offer the
 * update. Requests without both headers (other clients) are not checked for a version.
 */
@Component
public class AppGate {

    /** The app information, always open: the app reads maintenance and versions from it at start. */
    public static final String INFO = "/api/v1/app";
    /** The version of the app making the request ({@code 1.2.0}). */
    public static final String VERSION_HEADER = "X-App-Version";
    /** The platform it runs on ({@link AppPlatform}: {@code android}, {@code ios}). */
    public static final String PLATFORM_HEADER = AppPlatform.HEADER;
    static final String UPDATE_REQUIRED = "새 버전으로 업데이트해야 이용할 수 있습니다.";

    private final AppSettings settings;
    private final SecurityProblemWriter problems;

    public AppGate(AppSettings settings, SecurityProblemWriter problems) {
        this.settings = settings;
        this.problems = problems;
    }

    public OncePerRequestFilter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return INFO.equals(request.getRequestURI().substring(request.getContextPath().length()));
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                var current = settings.current();
                if (current.maintenance()) {
                    problems.write(request, response, HttpStatus.SERVICE_UNAVAILABLE, current.maintenanceMessage(),
                            Map.of(ProblemCode.NAME, ProblemCode.MAINTENANCE, "maintenance", true));
                    return;
                }
                var version = AppVersion.parse(request.getHeader(VERSION_HEADER));
                var minVersion = current.versionsFor(AppPlatform.parse(request.getHeader(PLATFORM_HEADER))).min();
                if (AppVersion.olderThan(version, minVersion)) {
                    problems.write(request, response, HttpStatus.UPGRADE_REQUIRED, UPDATE_REQUIRED,
                            Map.of(ProblemCode.NAME, ProblemCode.UPDATE_REQUIRED, "updateRequired", true, "minVersion", minVersion.get().toString(),
                                    "androidStoreUrl", current.androidStoreUrl(), "iosStoreUrl", current.iosStoreUrl()));
                    return;
                }
                chain.doFilter(request, response);
            }
        };
    }
}
