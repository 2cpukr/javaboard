package com.javaboard.service.board;

import com.javaboard.exception.BusinessException;
import com.javaboard.exception.ProblemCode;
import org.springframework.http.HttpStatus;

/**
 * Refuses (403) a post whose content is closed to the viewer ({@code BoardSkin.closedNotice}); the message is the
 * notice, which the post page shows instead of the content.
 */
public class ClosedPostException extends BusinessException {

    public ClosedPostException(String notice) {
        super(HttpStatus.FORBIDDEN, notice);
    }

    @Override
    public String getCode() {
        return ProblemCode.POST_CLOSED;
    }
}
