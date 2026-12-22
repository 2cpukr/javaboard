package com.javaboard.exception;

import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/** A request (400) with one or more fields that break the form's rules; the message is the first one's reason. */
public class InvalidFieldsException extends BusinessException {

    private final transient Map<String, List<String>> errors;

    /** @param errors why, by field; the first is the message */
    public InvalidFieldsException(Map<String, List<String>> errors) {
        super(HttpStatus.BAD_REQUEST, errors.keySet().iterator().next(), errors.values().iterator().next().getFirst());
        this.errors = errors;
    }

    @Override
    public Map<String, List<String>> getErrors() {
        return errors;
    }
}
