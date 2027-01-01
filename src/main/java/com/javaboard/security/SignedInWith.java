package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.session.Session;

import java.time.Instant;
import java.util.function.Function;

/**
 * With what and when a browser was signed in, kept in the session itself so it is gone with it and another device's
 * sign-in never shows instead (user decision 2027-01-01): the profile card shows the mark of the SNS next to the
 * nickname, and 내 정보 and 로그인한 기기 name it. The member app's is in its own sign-in ({@code AppSession}).
 *
 * @param method {@link #USERNAME} or the SNS's id; {@code null} for a session signed in before this was kept, whose time is when the session began
 */
public record SignedInWith(String method, Instant at) {

    public static final String USERNAME = "username";

    // Sessions are in the database: these names must not change.
    private static final String METHOD_ATTRIBUTE = "javaboard.session.SIGN_IN_METHOD";
    private static final String TIME_ATTRIBUTE = "javaboard.session.SIGNED_IN_AT";

    /** Notes a sign-in that just passed; going to an SNS and back while signed in is none. */
    public static void remember(HttpServletRequest request, String method) {
        var session = request.getSession();
        session.setAttribute(METHOD_ATTRIBUTE, method);
        session.setAttribute(TIME_ATTRIBUTE, Instant.now().toEpochMilli());
    }

    public static SignedInWith of(HttpServletRequest request) {
        var session = request.getSession();
        return of(session::getAttribute, Instant.ofEpochMilli(session.getCreationTime()));
    }

    public static SignedInWith of(Session session) {
        return of(session::getAttribute, session.getCreationTime());
    }

    private static SignedInWith of(Function<String, Object> attributes, Instant begun) {
        return new SignedInWith((String) attributes.apply(METHOD_ATTRIBUTE),
                attributes.apply(TIME_ATTRIBUTE) instanceof Long at ? Instant.ofEpochMilli(at) : begun);
    }
}
