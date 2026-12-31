package com.javaboard.service.posting;

import java.time.Instant;
import java.util.Optional;

/**
 * Something other than how much was written that stops a member from writing posts and comments for a while
 * ({@link PostingLimits} asks each one).
 */
public interface WritingStop {

    /**
     * @param until  the moment they may write again
     * @param reason a sentence of why, as the member reads it
     */
    record Stop(Instant until, String reason) {
    }

    /** Empty when it does not stop this member now. */
    Optional<Stop> of(Long memberId);
}
