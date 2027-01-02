package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** 401 for the admin API as a problem body, without a Basic challenge: the API takes no password, only the screens' session. */
@Component
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    static final String DETAIL = "인증이 필요합니다.";

    private final SecurityProblemWriter writer;

    ProblemAuthenticationEntryPoint(SecurityProblemWriter writer) {
        this.writer = writer;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        writer.write(request, response, HttpStatus.UNAUTHORIZED, DETAIL);
    }
}
