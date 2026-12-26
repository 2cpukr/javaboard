package com.javaboard.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import com.javaboard.service.errorlog.ServerErrorLog;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Records the errors no controller handler caught (a filter, a page template failing while it is written) in the
 * error records ({@link ServerErrorLog}) before the server answers 500. The first filter of every request.
 * <p>
 * Some things that reach here are the request's doing, not the server's, and are answered without a record or an
 * alert, so nobody can fill the error records or ring the administrators by sending them:
 * a query string or form that cannot be decoded ({@code ?q=%ff}, 400), a browser's second request (a double click)
 * that tried to add the same new attribute to its session as the first (409 when the answer was not sent yet; the
 * first request's attribute stays), and a body that ran past the size limit while it was read ({@link BodyTooLargeException}, 413).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UncaughtErrorFilter extends OncePerRequestFilter {

    /** Tomcat's refusal of parameters it cannot decode; named, so the filter does not depend on the server's classes. */
    private static final String UNDECODABLE = "org.apache.tomcat.util.http.InvalidParameterException";
    private static final Logger log = LoggerFactory.getLogger(UncaughtErrorFilter.class);

    private final ServerErrorLog serverErrors;

    public UncaughtErrorFilter(ServerErrorLog serverErrors) {
        this.serverErrors = serverErrors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException | Error error) {
            int status = requestFault(error);
            if (status != 0) {
                log.debug("Refused with {}: {}", status, error.toString());
                if (!response.isCommitted()) {
                    response.sendError(status);
                }
                return;
            }
            serverErrors.record(request, error instanceof ServletException servlet && servlet.getRootCause() != null
                    ? servlet.getRootCause() : error, HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            throw error;
        }
    }

    /** The status to answer when the error is the request's own fault (see the class comment); 0 otherwise. */
    public static int requestFault(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof BodyTooLargeException) {
                return HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE;
            }
            if (UNDECODABLE.equals(cause.getClass().getName())) {
                return HttpServletResponse.SC_BAD_REQUEST;
            }
            if (cause instanceof DuplicateKeyException && String.valueOf(cause.getMessage()).contains("SPRING_SESSION_ATTRIBUTES")) {
                return HttpServletResponse.SC_CONFLICT;
            }
        }
        return 0;
    }
}
