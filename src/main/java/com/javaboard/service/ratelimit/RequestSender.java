package com.javaboard.service.ratelimit;

import com.javaboard.service.visitor.VisitorAgent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.regex.Pattern;

/**
 * What a request says it was sent by and what it asked for, as a throttling record keeps them: the User-Agent and the
 * path without the query string, both cut short. A long key in the path (the link of a mail) is left out.
 */
public record RequestSender(String userAgent, String path) {

    static final int MAX_USER_AGENT = 300;
    static final int MAX_PATH = 120;
    private static final Pattern KEY = Pattern.compile("(?<=/)[A-Za-z0-9_-]{20,}(?=/|$)");
    /** Neither known: not a web request. */
    static final RequestSender NONE = new RequestSender("", "");

    public RequestSender {
        userAgent = VisitorAgent.forStorage(userAgent, MAX_USER_AGENT);
        path = VisitorAgent.forStorage(KEY.matcher(path == null ? "" : path).replaceAll("…"), MAX_PATH);
    }

    public static RequestSender of(HttpServletRequest request) {
        var path = request.getRequestURI();
        return new RequestSender(request.getHeader(HttpHeaders.USER_AGENT),
                path == null ? "" : path.substring(request.getContextPath() == null ? 0 : request.getContextPath().length()));
    }

    /** Of the request being answered. */
    static RequestSender current() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes web
                ? of(web.getRequest()) : NONE;
    }
}
