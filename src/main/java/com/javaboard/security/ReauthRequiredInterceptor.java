package com.javaboard.security;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.reauth.PasswordReauth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.util.HashMap;
import java.util.Locale;

/**
 * Lets a {@link ReauthRequired} request through only from a member who confirmed who they are in this session: before, or
 * with the password the row's form carries ({@link #PASSWORD}), so it is asked once and next to what is changed. Otherwise
 * nothing changes and the browser goes back to the row ({@link ReauthTarget}), which opens with the reason
 * ({@link #MESSAGE}) and what was typed ({@link #TYPED}). Someone holding only a stolen sign-in cannot change the account by
 * posting to it directly.
 */
public class ReauthRequiredInterceptor implements HandlerInterceptor {

    /** The form's box for the password; sent only while the member has not confirmed yet. */
    public static final String PASSWORD = "currentPassword";
    /** Flash attributes for the page the browser goes back to. */
    public static final String MESSAGE = "reauthMessage";
    public static final String TYPED = "reauthTyped";
    public static final String EXPIRED = "본인 확인 시간이 지나 저장하지 못했습니다. 비밀번호를 입력하고 다시 저장하세요.";
    /** What a row's form may hold: a few boxes, the longest a profile text ({@code MemberBioLimit}). */
    private static final int KEPT_BOXES = 10;
    private static final int KEPT_LENGTH = 5_000;

    private final PasswordReauth passwords;

    public ReauthRequiredInterceptor(PasswordReauth passwords) {
        this.passwords = passwords;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method) || !required(method)) {
            return true;
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)) {
            return refuse(request, response, null);
        }
        if (ReauthSession.confirmed(request, principal.getUserId())) {
            return true;
        }
        try {
            passwords.confirm(principal.getUserId(), request.getParameter(PASSWORD), request.getRemoteAddr(),
                    SecurityFailureAuditor.userAgent(request));
        } catch (BusinessException e) {
            // A form without the box was opened while the confirmation lasted, and it has run out since.
            boolean expired = request.getParameter(PASSWORD) == null && MemberSelfService.PASSWORD_REQUIRED.equals(e.getMessage());
            return refuse(request, response, expired ? EXPIRED : e.getMessage());
        }
        ReauthSession.confirm(request, principal.getUserId());
        return true;
    }

    private static boolean required(HandlerMethod method) {
        return AnnotatedElementUtils.hasAnnotation(method.getMethod(), ReauthRequired.class)
                || AnnotatedElementUtils.hasAnnotation(method.getBeanType(), ReauthRequired.class);
    }

    private static boolean refuse(HttpServletRequest request, HttpServletResponse response, String message) {
        var row = ReauthTarget.of(request.getParameter(ReauthTarget.ROW));
        var location = request.getContextPath() + row.path();
        var flash = RequestContextUtils.getOutputFlashMap(request);
        if (message != null && flash != null) {
            flash.put(MESSAGE, message);
            flash.put(TYPED, typed(request));
            RequestContextUtils.saveOutputFlashMap(location, request, response);
        }
        response.setStatus(HttpServletResponse.SC_FOUND);
        response.setHeader(HttpHeaders.LOCATION, location);
        return false;
    }

    /** What was typed in the row, so that it need not be typed again; never a password. */
    private static HashMap<String, String> typed(HttpServletRequest request) {
        var typed = new HashMap<String, String>();
        request.getParameterMap().entrySet().stream()
                .filter(box -> !box.getKey().toLowerCase(Locale.ROOT).contains("password") && !box.getKey().equals("_csrf"))
                .filter(box -> box.getValue().length == 1 && box.getValue()[0].length() <= KEPT_LENGTH)
                .limit(KEPT_BOXES).forEach(box -> typed.put(box.getKey(), box.getValue()[0]));
        return typed;
    }
}
