package com.javaboard.security;

/**
 * A request whose body ran past the ceiling {@link RequestBodySizeLimit} allows while it was being read (a body that
 * did not declare its length, or declared less than it sent). Thrown from the capped stream, it is the request's own
 * fault, so {@link UncaughtErrorFilter} answers 413 without an error record or an alert.
 */
public class BodyTooLargeException extends RuntimeException {

    public BodyTooLargeException() {
        super("Request body over the limit");
    }
}
