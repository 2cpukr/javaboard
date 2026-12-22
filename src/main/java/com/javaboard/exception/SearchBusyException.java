package com.javaboard.exception;

import org.springframework.http.HttpStatus;

/** Too many searches ran at once, so this one was not started ({@code SearchRuns}): 503, to be tried again shortly. */
public class SearchBusyException extends BusinessException {

    public static final String MESSAGE = "지금 검색이 많습니다. 잠시 뒤 다시 검색해 주세요.";

    public SearchBusyException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, MESSAGE);
    }
}
