package com.javaboard.security.social;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;

/**
 * The refresh token that came with an SNS sign-in, held for that request alone: {@link SocialLoginHandler} hands it on
 * with the profile for a provider that needs one to end the connection ({@link SocialProvider#revokesWithToken}), and
 * every other token is forgotten.
 */
public final class SocialRevokeToken {

    private static final String ATTRIBUTE = SocialRevokeToken.class.getName();
    /** {@code user_oauth_accounts.revoke_token}; Apple's are far shorter. */
    private static final int LONGEST = 1000;

    private SocialRevokeToken() {
    }

    public static void hold(HttpServletRequest request, OAuth2AuthorizedClient client) {
        if (client.getRefreshToken() != null && client.getRefreshToken().getTokenValue().length() <= LONGEST) {
            request.setAttribute(ATTRIBUTE, client.getRefreshToken().getTokenValue());
        }
    }

    /** The token, or {@code null} when the provider sent none. */
    static String of(HttpServletRequest request) {
        return (String) request.getAttribute(ATTRIBUTE);
    }
}
