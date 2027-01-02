package com.javaboard.controller.board;

import com.javaboard.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Answers a form sent in place (site-ui/board.js, comment-send.js) that then opens a post: where ({@code address}), or
 * why it was refused ({@code error}, with the refusal's status), which shows while the page stays. {@code fields} are the
 * reasons by the boxes of the form they belong to, shown at those (site-ui/form-errors.js); empty for a refusal of the whole.
 */
public record SentAnswer(String address, String error, Map<String, String> fields) {

    SentAnswer(String address, String error) {
        this(address, error, Map.of());
    }

    /** The same for a form with boxes of its own: what is wrong in them, else what {@code act} says. */
    static ResponseEntity<SentAnswer> of(BindingResult result, HttpServletRequest request, Supplier<String> act) {
        if (result.hasErrors()) {
            return ResponseEntity.badRequest().body(refused(result));
        }
        return of(act, request);
    }

    /** Does {@code act}, which returns the path to open. */
    static ResponseEntity<SentAnswer> of(Supplier<String> act, HttpServletRequest request) {
        try {
            return ResponseEntity.ok(new SentAnswer(request.getContextPath() + act.get(), null));
        } catch (BusinessException e) {
            return ResponseEntity.status(e.getStatus()).body(refused(e));
        }
    }

    /** Without boxes when something is wrong with the form as a whole, which is said first. */
    static SentAnswer refused(BindingResult result) {
        if (result.hasGlobalErrors()) {
            return new SentAnswer(null, result.getGlobalErrors().getFirst().getDefaultMessage());
        }
        var fields = new LinkedHashMap<String, String>();
        result.getFieldErrors().forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return new SentAnswer(null, result.getAllErrors().getFirst().getDefaultMessage(), fields);
    }

    private static SentAnswer refused(BusinessException e) {
        var fields = new LinkedHashMap<String, String>();
        e.getErrors().forEach((field, reasons) -> fields.put(field, reasons.getFirst()));
        return new SentAnswer(null, e.getMessage(), fields);
    }
}
