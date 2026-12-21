package com.javaboard.service.errorlog;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.visitor.VisitorAgent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Where a request came from, as the error records keep it: method, path without the query string (which can carry
 * secrets) cut to {@code maxPath} characters, the signed-in account's id or none, the client address and the browser.
 * The slow query records ({@code service/slowquery}) keep the same method, path and account.
 */
public record RequestOrigin(String method, String path, Long userId, String ipAddress, String userAgent) {

    public static RequestOrigin of(HttpServletRequest request, int maxPath, int maxUserAgent) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return new RequestOrigin(cut(request.getMethod(), 10), cut(VisitorAgent.forStorage(path, Integer.MAX_VALUE), maxPath),
                signedInUserId(), request.getRemoteAddr(),
                VisitorAgent.forStorage(request.getHeader("User-Agent"), maxUserAgent));
    }

    public static String cut(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    private static Long signedInUserId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? principal.getUserId() : null;
    }
}
