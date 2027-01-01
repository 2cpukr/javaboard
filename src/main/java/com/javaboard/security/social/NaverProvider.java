package com.javaboard.security.social;

import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * 네이버 로그인: the user info answer wraps the user in {@code response} (id, email, nickname). Naver does not say
 * whether the email was checked (it may be any contact address), so only an {@code @naver.com} address, the account's
 * own mailbox, counts as verified.
 */
@Component
@Order(1)
public class NaverProvider extends ConfiguredSocialProvider {

    public NaverProvider(SocialProperties properties) {
        super("naver", "네이버", "N", properties);
    }

    @Override
    protected ClientRegistration.Builder endpoints(ClientRegistration.Builder builder) {
        return builder
                .authorizationUri("https://nid.naver.com/oauth2.0/authorize")
                .tokenUri("https://nid.naver.com/oauth2.0/token")
                .userInfoUri("https://openapi.naver.com/v1/nid/me")
                .userNameAttributeName("response");
    }

    /** 네이버 로그인 재인증: the ID and password are asked whatever the browser's sign-in. */
    @Override
    public Map<String, Object> signInAgainParameters() {
        return Map.of("auth_type", "reauthenticate");
    }

    @Override
    public SocialProfile profile(OAuth2User user) {
        var response = object(user.getAttributes(), "response");
        var email = text(response, "email");
        return new SocialProfile(id(), text(response, "id"), email, text(response, "nickname"),
                email != null && email.toLowerCase(Locale.ROOT).endsWith("@naver.com"));
    }
}
