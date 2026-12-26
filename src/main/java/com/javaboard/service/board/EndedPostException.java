package com.javaboard.service.board;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Refuses (403) a post its skin made secret because it is over ({@code BoardSkin.endedNotice}, e.g. a closed trade);
 * the message is the notice, and the page leads back to the board's list.
 */
public class EndedPostException extends BusinessException {

    public EndedPostException(String notice) {
        super(HttpStatus.FORBIDDEN, notice);
    }
}
