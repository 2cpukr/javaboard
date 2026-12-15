package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Refuses a {@link ReauthRequired} request of a member who has not confirmed who they are in this session (or whose
 * confirmation ran out): the browser goes to the page that asks for it ({@code 302}), and nothing changes. Someone
 * holding only a stolen sign-in cannot change the account by posting to it directly.
 */
public class ReauthRequiredInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        var required = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), ReauthRequired.class);
        if (required == null) {
            required = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), ReauthRequired.class);
        }
        if (required == null) {
            return true;
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && ReauthSession.confirmed(request, principal.getUserId())) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_FOUND);
        response.setHeader("Location", request.getContextPath() + required.value().path() + "?reauthExpired");
        return false;
    }
}
