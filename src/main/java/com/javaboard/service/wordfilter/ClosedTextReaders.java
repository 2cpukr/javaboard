package com.javaboard.service.wordfilter;

import java.util.function.Predicate;

/**
 * Tells whose closed texts (secret posts and comments, 1:1 inquiries) the word search may show: the banned-word menu
 * alone does not open them.
 */
public interface ClosedTextReaders {

    /** Whether the signed-in administrator may read the closed texts of a board (its id). */
    Predicate<Long> ofCurrentAdmin();
}
