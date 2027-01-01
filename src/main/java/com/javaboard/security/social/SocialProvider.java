package com.javaboard.security.social;

import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Map;
import java.util.Optional;

/**
 * One SNS sign-in provider. Add a provider by adding a {@code @Component} that implements this (usually through
 * {@link ConfiguredSocialProvider}), its settings in application.yml and its button color in
 * {@code src/main/tailwind/site.css} ({@code .social-<id>}); {@link SocialProviders} picks it up.
 */
public interface SocialProvider {

    /** The registration id, used in URLs ({@code /oauth2/authorization/<id>}) and stored in {@code user_oauth_accounts.provider}. */
    String id();

    /** The name shown to people, e.g. 네이버. */
    String label();

    /** The short mark on the provider's button. */
    String mark();

    /** The OAuth 2.0 client registration, or empty while the provider is not configured (it is then not offered). */
    Optional<ClientRegistration> registration();

    /** Reads the provider's user (from its user info endpoint or ID token). */
    SocialProfile profile(OAuth2User user);

    /** Extra parameters for the authorization request. */
    default Map<String, Object> authorizationParameters() {
        return Map.of();
    }

    /**
     * Extra parameters that make the provider ask the person to sign in again although their browser is signed in
     * there, for linking an account and for confirming who they are ({@link SocialSession#asksAgain}): an account
     * that merely happens to be signed in on a shared computer must not count. Empty where the provider has no way to ask.
     */
    default Map<String, Object> signInAgainParameters() {
        return Map.of();
    }

    /**
     * Whether ending a person's connection with the site at the provider takes a token of theirs
     * ({@code user_oauth_accounts.revoke_token}), so the one a sign-in brings is kept until the member withdraws.
     */
    default boolean revokesWithToken() {
        return false;
    }

    /**
     * Whether the provider answers with a cross-site POST to the callback ({@code response_mode=form_post}); the
     * session cookie (SameSite=Lax) is not sent with it, so {@link FormPostCallbackBridge} turns it into a GET.
     */
    default boolean postsCallback() {
        return false;
    }
}
