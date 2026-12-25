package com.javaboard.security.admin;

import com.javaboard.security.AdminArea;
import com.javaboard.service.errorlog.NotFoundCounter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;

/**
 * The door of the admin area, before every other filter that looks at it (IP and User-Agent blocks, Spring Security).
 * With a secret path ({@link AdminAccess#prefix()}) it serves {@code /<secret>/admin/**} as {@code /admin/**}
 * ({@link AdminPathRequest}), writes the secret into redirects ({@link AdminLinks}) and page links ({@link AdminLinkBuilder}),
 * and answers the plain {@code /admin/**} and {@code /api/admin/**} with 404, as if there were no admin area. A client
 * outside the allowed addresses gets the same 404. A module door ({@link AdminEntrance}, {@code /<door>/...}) is served
 * the same way as {@code /admin/...}, marked with its door; a page that opens at another door is sent there (GET) or
 * answered with 404 ({@link AdminEntrances}). The check uses the decoded, normalised path, so
 * {@code /%61dmin} or {@code /x/../admin} cannot slip past it.
 */
@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 20)
public class AdminGateFilter extends OncePerRequestFilter {

    private final AdminAccess access;
    private final AdminEntrances entrances;
    private final NotFoundCounter notFound;

    public AdminGateFilter(AdminAccess access, AdminEntrances entrances, NotFoundCounter notFound) {
        this.access = access;
        this.entrances = entrances;
        this.notFound = notFound;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var prefix = access.prefix();
        HttpServletRequest served = request;
        if (!prefix.isEmpty()) {
            var path = decodedPath(request);
            if (path.startsWith(prefix + "/") && AdminArea.path(request).startsWith(prefix + "/")) {
                served = new AdminPathRequest(request, prefix);
                if (!entrances.adminArea(decodedPath(served))) {
                    notFound(served, response);
                    return;
                }
            } else if (entrances.adminArea(path)) {
                notFound(served, response);
                return;
            }
        }
        var door = entrances.at(decodedPath(served));
        if (door.isPresent()) {
            var doorPath = "/" + door.get().path();
            if (!AdminArea.path(served).startsWith(doorPath)) {
                notFound(served, response);
                return;
            }
            served = new AdminPathRequest(served, doorPath, "/admin");
            served.setAttribute(AdminEntrances.ATTRIBUTE, door.get());
        }
        var answer = prefix.isEmpty() && door.isEmpty() ? response : new AdminLinks(response, served, access, entrances);
        var servedPath = decodedPath(served);
        if (!AdminArea.contains(servedPath)) {
            chain.doFilter(served, answer);
            return;
        }
        if (!access.allows(request.getRemoteAddr())) {
            notFound(served, response);
            return;
        }
        var segment = AdminEntrances.segment(servedPath);
        if (entrances.elsewhere(door, segment)) {
            var owner = entrances.owner(segment);
            if (door.isEmpty() && owner.isPresent() && "GET".equals(request.getMethod())) {
                var query = request.getQueryString();
                response.sendRedirect(entrances.address(access, request.getContextPath() + servedPath
                        + (query == null ? "" : "?" + query), request.getContextPath(), request.getServerName(), owner));
            } else {
                notFound(served, response);
            }
            return;
        }
        chain.doFilter(served, answer);
    }

    /** 404, counted for "오류 기록" by the served address, which never holds the secret path. */
    private void notFound(HttpServletRequest served, HttpServletResponse response) throws IOException {
        notFound.countAdmin(served);
        response.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    /** The path the application maps, decoded and with {@code .} and {@code ..} resolved by the server. */
    private static String decodedPath(HttpServletRequest request) {
        return request.getServletPath() + Objects.toString(request.getPathInfo(), "");
    }
}
