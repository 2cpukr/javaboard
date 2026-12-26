package com.javaboard.controller.board;

import com.javaboard.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;

import java.util.function.Supplier;

/**
 * Answers a form sent in place (site-ui/board.js, comment-send.js) that then opens a post: where ({@code address}), or
 * why it was refused ({@code error}, with the refusal's status), which shows while the page stays.
 */
public record SentAnswer(String address, String error) {

    /** Does {@code act}, which returns the path to open. */
    static ResponseEntity<SentAnswer> of(Supplier<String> act, HttpServletRequest request) {
        try {
            return ResponseEntity.ok(new SentAnswer(request.getContextPath() + act.get(), null));
        } catch (BusinessException e) {
            return ResponseEntity.status(e.getStatus()).body(new SentAnswer(null, e.getMessage()));
        }
    }
}
