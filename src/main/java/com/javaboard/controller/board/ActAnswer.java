package com.javaboard.controller.board;

import com.javaboard.exception.BusinessException;
import org.springframework.http.ResponseEntity;

import java.util.function.Supplier;

/**
 * Answers a button sent in place (site-ui/board.js, forms marked {@code data-act}): what it did ({@code message}), or
 * why it was refused ({@code error}, with the refusal's status), which shows beside the button while the page stays.
 */
public record ActAnswer(String message, String error) {

    /** Does {@code act}, which returns what it did. */
    static ResponseEntity<ActAnswer> of(Supplier<String> act) {
        try {
            return ResponseEntity.ok(new ActAnswer(act.get(), null));
        } catch (BusinessException e) {
            return ResponseEntity.status(e.getStatus()).body(new ActAnswer(null, e.getMessage()));
        }
    }
}
