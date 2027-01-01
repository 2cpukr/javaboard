package com.javaboard.security.social;

import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Google (OpenID Connect): the user is the ID token's {@code sub}, with {@code email} (verified when
 * {@code email_verified}) and {@code name}. */
@Component
@Order(3)
public class GoogleProvider extends ConfiguredSocialProvider {

    public GoogleProvider(SocialProperties properties) {
        super("google", "구글", "G", properties);
    }

    @Override
    protected ClientRegistration.Builder endpoints(ClientRegistration.Builder builder) {
        return builder
                .scope("openid", "profile", "email")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://www.googleapis.com/oauth2/v4/token")
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .issuerUri("https://accounts.google.com")
                .userInfoUri("https://www.googleapis.com/oauth2/v3/userinfo")
                .userNameAttributeName("sub");
    }

    /** Google cannot be told to ask for the password; the nearest is its page for choosing the account. */
    @Override
    public Map<String, Object> signInAgainParameters() {
        return Map.of("prompt", "select_account");
    }

    @Override
    public SocialProfile profile(OAuth2User user) {
        var attributes = user.getAttributes();
        return new SocialProfile(id(), text(attributes, "sub"), text(attributes, "email"), text(attributes, "name"),
                "true".equals(text(attributes, "email_verified")));
    }
}
