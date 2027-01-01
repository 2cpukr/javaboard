package com.javaboard.security.social.disconnect;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Optional;

/**
 * What one SNS reports when a person ends its connection with the site over there (or leaves the SNS). Add an SNS by
 * adding a {@code @Component} that implements this; its notices then arrive at {@link SocialDisconnects#PATH}{@code <provider>}.
 */
public interface DisconnectNotice {

    /** The provider id, as in {@code user_oauth_accounts.provider}. */
    String provider();

    /** Whether the keys that prove a notice are set; without them no notice is taken. */
    boolean configured();

    /** What the notice says; empty when it is not proven to be the SNS's own. */
    Optional<Ended> read(HttpServletRequest request);

    /**
     * A connection that ended at the SNS.
     *
     * @param user the person's id at the SNS, or {@code null} when the notice is about something else
     * @param at   when it ended
     */
    record Ended(String user, Instant at) {

        static final Ended NOTHING = new Ended(null, null);

        static Ended now(String user) {
            return new Ended(user, Instant.now());
        }
    }

    /** The answer the SNS takes as received. */
    HttpStatus received();
}
