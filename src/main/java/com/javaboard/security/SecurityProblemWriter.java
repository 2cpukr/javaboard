package com.javaboard.security;

import com.javaboard.exception.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.Map;

/**
 * Writes refused requests as {@code application/problem+json}, before any controller runs, with the same {@code code}
 * as the ones refused later ({@link ProblemCode}).
 */
@Component
public class SecurityProblemWriter {

    private final JsonMapper jsonMapper;

    SecurityProblemWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String detail)
            throws IOException {
        write(request, response, status, detail, Map.of());
    }

    /** A problem with more fields for the client (e.g. {@code maintenance: true}). */
    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String detail,
                      Map<String, Object> properties) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(ProblemCode.NAME, ProblemCode.of(status));
        properties.forEach(problem::setProperty);
        problem.setInstance(URI.create(request.getRequestURI()));
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }
}
