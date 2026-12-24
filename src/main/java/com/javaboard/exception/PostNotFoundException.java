package com.javaboard.exception;

import org.springframework.http.HttpStatus;

/** 404 for a post that is not on the board (deleted, on another board, or never written); the board itself is there. */
public class PostNotFoundException extends BusinessException {

    public PostNotFoundException() {
        super(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다.");
    }
}
