package com.javaboard.security.social;

import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Sign in with Apple (OpenID Connect). The client secret is a short-lived JWT signed with the app's key
 * ({@link AppleClientSecret}). Asking for the email makes Apple answer with a cross-site POST
 * ({@code response_mode=form_post}). The user is the ID token's {@code sub} with its {@code email} (possibly a private
 * relay address; verified when {@code email_verified}); Apple shares no nickname in the token, so members choose one.
 */
@Component
@Order(4)
public class AppleProvider extends ConfiguredSocialProvider {

    static final String ISSUER = "https://appleid.apple.com";

    private final AppleClientSecret clientSecret;

    public AppleProvider(SocialProperties properties) {
        super("apple", "애플", "A", properties);
        this.clientSecret = new AppleClientSecret(settings, ISSUER);
    }

    @Override
    protected boolean configured() {
        return SocialProperties.Provider.allSet(settings.clientId(), settings.teamId(), settings.keyId(),
                settings.privateKeyPath());
    }

    @Override
    protected String clientSecret() {
        return clientSecret.current();
    }

    @Override
    protected ClientRegistration.Builder endpoints(ClientRegistration.Builder builder) {
        return builder
                .scope("openid", "email", "name")
                .authorizationUri(ISSUER + "/auth/authorize")
                .tokenUri(ISSUER + "/auth/token")
                .jwkSetUri(ISSUER + "/auth/keys")
                .issuerUri(ISSUER)
                .userNameAttributeName("sub");
    }

    @Override
    public Map<String, Object> authorizationParameters() {
        return Map.of("response_mode", "form_post");
    }

    @Override
    public boolean postsCallback() {
        return true;
    }

    @Override
    public boolean revokesWithToken() {
        return true;
    }

    @Override
    public SocialProfile profile(OAuth2User user) {
        var attributes = user.getAttributes();
        return new SocialProfile(id(), text(attributes, "sub"), text(attributes, "email"), null,
                "true".equals(text(attributes, "email_verified")));
    }
}
