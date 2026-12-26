package com.javaboard.service.board;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/** Refuses (403) a secret post the viewer may not see ({@link SecretReaders}). */
public class SecretPostException extends BusinessException {

    public SecretPostException() {
        this(SecretAccess.REFUSED);
    }

    protected SecretPostException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
