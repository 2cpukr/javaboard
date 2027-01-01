package com.javaboard.security.social.disconnect;

import com.javaboard.security.social.AppleProvider;
import com.javaboard.security.social.SocialCalls;
import com.javaboard.security.social.SocialProperties;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.StringUtils;

/**
 * Apple's token revocation, which Apple asks for when an account is deleted. It takes the refresh token of the person's
 * last sign-in here and the site's client secret; a token already worthless is answered like a good one.
 */
@Component
class AppleUnlink implements SocialUnlink {

    private static final String ADDRESS = "https://appleid.apple.com/auth/revoke";

    private final AppleProvider apple;
    private final SocialProperties.Provider settings;
    private final SocialCalls calls;

    AppleUnlink(AppleProvider apple, SocialProperties properties, SocialCalls calls) {
        this.apple = apple;
        this.settings = properties.provider(provider());
        this.calls = calls;
    }

    @Override
    public String provider() {
        return "apple";
    }

    @Override
    public boolean possible(String revokeToken) {
        return revokeToken != null && apple.registration().isPresent();
    }

    @Override
    public void unlink(String providerUserId, String revokeToken) {
        var client = apple.registration().orElseThrow();
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", client.getClientId());
        form.add("client_secret", client.getClientSecret());
        form.add("token", revokeToken);
        form.add("token_type_hint", "refresh_token");
        calls.others().postForEntity(StringUtils.hasText(settings.unlinkUri()) ? settings.unlinkUri() : ADDRESS,
                new HttpEntity<>(form, headers), Void.class);
    }
}
