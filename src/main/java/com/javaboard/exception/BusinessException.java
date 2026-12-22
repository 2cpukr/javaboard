package com.javaboard.exception;

import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/**
 * A request that breaks a business rule. Returned to API clients as a ProblemDetail with the given status
 * and message, so the message must be safe to show to users.
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String field;

    public BusinessException(HttpStatus status, String message) {
        this(status, null, message);
    }

    /** A rule broken by one input field (e.g. {@code email}), so form pages can show the message next to it. */
    public BusinessException(HttpStatus status, String field, String message) {
        super(message);
        this.status = status;
        this.field = field;
    }

    public HttpStatus getStatus() {
        return status;
    }

    /** The input field the message belongs to, or {@code null} for the request as a whole. */
    public String getField() {
        return field;
    }

    /** What API clients act on ({@link ProblemCode}); a refusal they must tell apart from others overrides it. */
    public String getCode() {
        return field != null && status == HttpStatus.BAD_REQUEST ? ProblemCode.INVALID_FIELDS : ProblemCode.of(status);
    }

    /** Why, by input field; empty when the refusal is about the request as a whole. */
    public Map<String, List<String>> getErrors() {
        return field == null ? Map.of() : Map.of(field, List.of(getMessage()));
    }
}
