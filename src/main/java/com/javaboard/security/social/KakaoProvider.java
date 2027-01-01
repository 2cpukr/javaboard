package com.javaboard.security.social;

import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 카카오 로그인: the user is {@code id}, with {@code kakao_account.email} (only with the account_email consent, which
 * Kakao grants to business apps) and {@code kakao_account.profile.nickname}; the email counts as verified when
 * {@code is_email_valid} and {@code is_email_verified} are both true.
 */
@Component
@Order(2)
public class KakaoProvider extends ConfiguredSocialProvider {

    public KakaoProvider(SocialProperties properties) {
        super("kakao", "카카오", "K", properties);
    }

    @Override
    protected ClientRegistration.Builder endpoints(ClientRegistration.Builder builder) {
        return builder
                .scope("profile_nickname", "account_email")
                .authorizationUri("https://kauth.kakao.com/oauth/authorize")
                .tokenUri("https://kauth.kakao.com/oauth/token")
                .userInfoUri("https://kapi.kakao.com/v2/user/me")
                .userNameAttributeName("id");
    }

    /** The Kakao account sign-in page shows whether signed in there or not. */
    @Override
    public Map<String, Object> signInAgainParameters() {
        return Map.of("prompt", "login");
    }

    @Override
    public SocialProfile profile(OAuth2User user) {
        var account = object(user.getAttributes(), "kakao_account");
        var nickname = text(object(account, "profile"), "nickname");
        if (nickname == null) {
            nickname = text(object(user.getAttributes(), "properties"), "nickname");
        }
        return new SocialProfile(id(), text(user.getAttributes(), "id"), text(account, "email"), nickname,
                "true".equals(text(account, "is_email_valid")) && "true".equals(text(account, "is_email_verified")));
    }
}
