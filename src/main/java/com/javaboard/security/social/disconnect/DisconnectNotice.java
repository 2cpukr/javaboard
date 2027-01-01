package com.javaboard.security.social.disconnect;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;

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

    /** The person's id at the SNS; empty when the notice is not proven to be the SNS's own. */
    Optional<String> provenUser(HttpServletRequest request);

    /** The answer the SNS takes as received. */
    HttpStatus received();
}
