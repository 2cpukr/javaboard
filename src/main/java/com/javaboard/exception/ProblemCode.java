package com.javaboard.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * The {@code code} of a refusal in the JSON APIs: a name that apps can act on, while {@code detail} is the sentence for
 * people and may be reworded. It is the status's name unless the refusal has one of its own (these, and
 * {@link BusinessException#getCode()}). A code once given keeps its meaning.
 */
public final class ProblemCode {

    /** The JSON member. */
    public static final String NAME = "code";

    /** 400: {@code errors} says why, field by field. */
    public static final String INVALID_FIELDS = "INVALID_FIELDS";

    /** 403: anyone may see the post is there, but its content is closed (a finished 구인 post); no permission helps. */
    public static final String POST_CLOSED = "POST_CLOSED";

    /** 403: signing up in the app needs the check for people first ({@code /challenge/app}, header {@code X-Human-Ticket}). */
    public static final String HUMAN_CHECK_REQUIRED = "HUMAN_CHECK_REQUIRED";

    /** 403: administrators closed signing up for now; {@code detail} has their notice. */
    public static final String SIGNUP_CLOSED = "SIGNUP_CLOSED";

    /** 403: members may only read for now; {@code detail} has the administrators' notice. */
    public static final String READ_ONLY = "READ_ONLY";

    /** 403: members may not sign in for now; a sign-in the app keeps works again afterwards. */
    public static final String SIGN_IN_CLOSED = "SIGN_IN_CLOSED";

    /** 503: the app is under maintenance. */
    public static final String MAINTENANCE = "MAINTENANCE";

    /** 426: this app version is too old. */
    public static final String UPDATE_REQUIRED = "UPDATE_REQUIRED";

    private ProblemCode() {
    }

    /** The status's own code, e.g. {@code NOT_FOUND}. */
    public static String of(HttpStatusCode status) {
        var known = HttpStatus.resolve(status.value());
        return known == null ? "HTTP_" + status.value() : known.name();
    }
}
