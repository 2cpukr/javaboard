package com.javaboard.security.social.disconnect;

import com.javaboard.security.social.SocialCalls;
import com.javaboard.security.social.SocialProperties;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;

/**
 * 카카오 연결 해제: the admin key and the person's id are enough, and Kakao sends no notice
 * ({@link KakaoDisconnectNotice}) of a connection the site ended itself.
 */
@Component
class KakaoUnlink implements SocialUnlink {

    private static final String ADDRESS = "https://kapi.kakao.com/v1/user/unlink";
    /** Kakao's answer for a person who is not connected (any more). */
    private static final String NOT_CONNECTED = "\"code\":-101";

    private final SocialProperties.Provider settings;
    private final SocialCalls calls;

    KakaoUnlink(SocialProperties properties, SocialCalls calls) {
        this.settings = properties.provider(provider());
        this.calls = calls;
    }

    @Override
    public String provider() {
        return "kakao";
    }

    @Override
    public boolean possible(String revokeToken) {
        return StringUtils.hasText(settings.adminKey());
    }

    @Override
    public void unlink(String providerUserId, String revokeToken) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set(HttpHeaders.AUTHORIZATION, "KakaoAK " + settings.adminKey().strip());
        var form = new LinkedMultiValueMap<String, String>();
        form.add("target_id_type", "user_id");
        form.add("target_id", providerUserId);
        try {
            calls.others().postForEntity(StringUtils.hasText(settings.unlinkUri()) ? settings.unlinkUri() : ADDRESS,
                    new HttpEntity<>(form, headers), Void.class);
        } catch (HttpClientErrorException e) {
            if (!e.getResponseBodyAsString().replaceAll("\\s", "").contains(NOT_CONNECTED)) {
                throw e;
            }
        }
    }
}
