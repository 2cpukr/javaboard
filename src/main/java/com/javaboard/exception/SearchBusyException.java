package com.javaboard.exception;

import org.springframework.http.HttpStatus;

/**
 * A search gave no answer ({@code SearchRuns}): too many ran at once, so this one was not started, or it took too long.
 * 503, to be tried again shortly or with other words.
 */
public class SearchBusyException extends BusinessException {

    public static final String MESSAGE = "지금 검색이 많습니다. 잠시 뒤 다시 검색해 주세요.";
    public static final String TOO_LONG = "찾아볼 글이 너무 많습니다. 덜 흔한 낱말을 더 넣어 주세요.";

    public SearchBusyException() {
        this(MESSAGE);
    }

    private SearchBusyException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    /** Its words are on so many posts that the database stopped reading them. */
    public static SearchBusyException tooLong() {
        return new SearchBusyException(TOO_LONG);
    }
}
