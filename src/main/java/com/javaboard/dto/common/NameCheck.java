package com.javaboard.dto.common;

import com.javaboard.exception.BusinessException;

/**
 * The answer to a form asking about one nickname before it is sent ({@code site-ui/name-box.js}): why the form would
 * refuse it, or {@code null} when it would not.
 */
public record NameCheck(String refused) {

    /** Runs the form's own rule for the nickname; its refusal is the answer. */
    public static NameCheck of(Runnable rule) {
        try {
            rule.run();
            return new NameCheck(null);
        } catch (BusinessException refusal) {
            return new NameCheck(refusal.getMessage());
        }
    }
}
